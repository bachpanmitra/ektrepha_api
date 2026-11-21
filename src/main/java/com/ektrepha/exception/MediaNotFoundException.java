package com.ektrepha.exception;

/** A media id was passed that either doesn't exist or doesn't belong to the booking/uploader it was supplied for (see Media's sha256-dedup javadoc). */
public class MediaNotFoundException extends RuntimeException {

	public MediaNotFoundException(String message) {
		super(message);
	}

}
