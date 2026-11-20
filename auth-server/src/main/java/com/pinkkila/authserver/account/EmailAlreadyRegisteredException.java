package com.pinkkila.authserver.account;

public class EmailAlreadyRegisteredException extends RuntimeException {

    public EmailAlreadyRegisteredException() {
        // No email in the message: exception messages end up in logs
        super("An account with this email already exists");
    }

}
