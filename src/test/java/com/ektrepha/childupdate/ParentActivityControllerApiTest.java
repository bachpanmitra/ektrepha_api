package com.ektrepha.childupdate;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.ektrepha.model.ActivityAlertStatus;
import com.ektrepha.model.ActivityAlertType;
import com.ektrepha.model.Booking;
import com.ektrepha.model.BookingDutyUpdate;
import com.ektrepha.model.BookingStatus;
import com.ektrepha.model.DutyUpdateType;
import com.ektrepha.model.Nanny;
import com.ektrepha.model.NannyVerificationStatus;
import com.ektrepha.model.Parent;
import com.ektrepha.model.ServiceType;
import com.ektrepha.model.User;
import com.ektrepha.model.UserSource;
import com.ektrepha.model.UserType;
import com.ektrepha.repository.ActivityAlertRepository;
import com.ektrepha.repository.BookingDutyUpdateRepository;
import com.ektrepha.repository.BookingRepository;
import com.ektrepha.repository.NannyRepository;
import com.ektrepha.repository.ParentRepository;
import com.ektrepha.repository.ServiceTypeRepository;
import com.ektrepha.repository.UserRepository;

/** HTTP-level coverage for the parent-facing Live Parent Updates timeline and "I'm worried" escalation (migration 058). */
@SpringBootTest
@Transactional
class ParentActivityControllerApiTest {

	@Autowired
	private WebApplicationContext webApplicationContext;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private ParentRepository parentRepository;
	@Autowired
	private NannyRepository nannyRepository;
	@Autowired
	private ServiceTypeRepository serviceTypeRepository;
	@Autowired
	private BookingRepository bookingRepository;
	@Autowired
	private BookingDutyUpdateRepository bookingDutyUpdateRepository;
	@Autowired
	private ActivityAlertRepository activityAlertRepository;

	private MockMvc mockMvc;
	private ServiceType childcare;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
				.apply(SecurityMockMvcConfigurers.springSecurity())
				.build();
		childcare = serviceTypeRepository.findByCode("childcare").orElseThrow();
	}

	private Parent createParent() {
		User user = userRepository.save(User.builder()
				.name("Activity Test Parent").email("activity-test-" + System.nanoTime() + "@example.com")
				.active(true).emailVerified(true).phoneVerified(true)
				.userSource(UserSource.EMAIL).userType(UserType.PARENT)
				.build());
		return parentRepository.save(Parent.builder().user(user).firstName("Test").build());
	}

	private Nanny createNanny() {
		User nannyUser = userRepository.save(User.builder()
				.name("Nanny").email("activity-nanny-" + System.nanoTime() + "@example.com")
				.active(true).emailVerified(true).phoneVerified(true)
				.userSource(UserSource.EMAIL).userType(UserType.NANNY)
				.build());
		return nannyRepository.save(Nanny.builder()
				.user(nannyUser).firstName("Priya").lastName("Sharma")
				.overallVerificationStatus(NannyVerificationStatus.APPROVED)
				.build());
	}

	private Booking createBooking(Parent parent, Nanny nanny, BookingStatus status) {
		Instant start = Instant.now().minusSeconds(600);
		Instant end = start.plusSeconds(4 * 3600);
		return bookingRepository.save(Booking.builder()
				.parent(parent).nanny(nanny).serviceType(childcare)
				.startTime(start).endTime(end).status(status)
				.totalAmount(new BigDecimal("1000.00"))
				.build());
	}

	private BookingDutyUpdate addUpdate(Booking booking, Nanny nanny, DutyUpdateType type, String payload) {
		return bookingDutyUpdateRepository.save(BookingDutyUpdate.builder()
				.booking(booking).nanny(nanny).type(type).payload(payload).build());
	}

	@Test
	void timeline_afterCursor_returnsOnlyLaterRowsAscending() throws Exception {
		Parent parent = createParent();
		Nanny nanny = createNanny();
		Booking booking = createBooking(parent, nanny, BookingStatus.IN_PROGRESS);
		BookingDutyUpdate first = addUpdate(booking, nanny, DutyUpdateType.MEAL, "Full meal");
		addUpdate(booking, nanny, DutyUpdateType.DIAPER, null);
		addUpdate(booking, nanny, DutyUpdateType.NAP_START, null);

		mockMvc.perform(get("/api/v1/bookings/" + booking.getId() + "/timeline")
				.param("after", first.getId().toString())
				.with(user(parent.getUser().getId().toString()).roles("PARENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[0].type", is("DIAPER")))
				.andExpect(jsonPath("$[1].type", is("NAP_START")));
	}

	@Test
	void timeline_anotherParentsBooking_isNotFound() throws Exception {
		Parent owner = createParent();
		Parent other = createParent();
		Nanny nanny = createNanny();
		Booking booking = createBooking(owner, nanny, BookingStatus.IN_PROGRESS);

		mockMvc.perform(get("/api/v1/bookings/" + booking.getId() + "/timeline")
				.with(user(other.getUser().getId().toString()).roles("PARENT")))
				.andExpect(status().isNotFound());
	}

	// A second "I'm worried" tap while the first alert is still OPEN must return the SAME alert
	// id, not create a duplicate (the DB's own partial unique index backs this, but the service
	// must check first rather than relying on a constraint-violation retry).
	@Test
	void worried_tappedTwice_returnsSameAlertIdempotently() throws Exception {
		Parent parent = createParent();
		Nanny nanny = createNanny();
		Booking booking = createBooking(parent, nanny, BookingStatus.IN_PROGRESS);

		String firstBody = mockMvc.perform(post("/api/v1/bookings/" + booking.getId() + "/worried")
				.with(user(parent.getUser().getId().toString()).roles("PARENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status", is("OPEN")))
				.andReturn().getResponse().getContentAsString();
		int firstId = Integer.parseInt(firstBody.replaceAll(".*\"id\":(\\d+).*", "$1"));

		mockMvc.perform(post("/api/v1/bookings/" + booking.getId() + "/worried")
				.with(user(parent.getUser().getId().toString()).roles("PARENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id", is(firstId)));

		assertEquals(1, activityAlertRepository.findByBooking_IdAndTypeAndStatus(
				booking.getId(), ActivityAlertType.PARENT_WORRIED, ActivityAlertStatus.OPEN).stream().count());
	}

}
