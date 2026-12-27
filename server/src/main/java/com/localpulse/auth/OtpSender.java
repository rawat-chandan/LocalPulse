package com.localpulse.auth;

/** Delivers a code to a phone. Plug in an SMS provider by adding a bean that implements this. */
public interface OtpSender {

    void send(String phone, String code);
}
