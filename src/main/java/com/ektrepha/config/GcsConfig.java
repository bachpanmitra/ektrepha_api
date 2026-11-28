package com.ektrepha.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.ektrepha.config.properties.AppProperties;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;

@Configuration
public class GcsConfig {

	// Reuses the Firebase service account key (app.firebase.service-account-path) rather than a
	// separate GCS credential - it already lives in the same GCP project, just needs a Storage
	// role granted on the bucket. Gated on app.gcs.enabled so no credential file needs to exist
	// (e.g. in CI) when GCS is off - GcsPhotoUrlService/GcsHealthCheckRunner take an Optional<Storage>
	// and already no-op on this same flag before ever needing the real bean.
	@Bean
	@ConditionalOnProperty(prefix = "app.gcs", name = "enabled", havingValue = "true")
	Storage storage(AppProperties appProperties) {
		try (FileInputStream serviceAccount = new FileInputStream(appProperties.firebase().serviceAccountPath())) {
			return StorageOptions.newBuilder()
					.setCredentials(GoogleCredentials.fromStream(serviceAccount))
					.build()
					.getService();
		} catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
