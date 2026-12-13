package com.pharmaguard.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class EmailServiceImpl implements EmailService {
    
    private static final Logger logger = LoggerFactory.getLogger(EmailServiceImpl.class);

    private final JavaMailSender mailSender;
    
    @Value("${pharmaguard.mail.from-address}")
    private String fromAddress;

    public EmailServiceImpl(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @Override
    public void sendOtp(String toEmail, String otp) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(toEmail);
            message.setSubject("PharmaGuard - Your OTP Verification Code");
            message.setText("Your PharmaGuard verification code is: " + otp + "\n\nThis code will expire in 10 minutes. Do not share this code with anyone.");
            
            mailSender.send(message);
        } catch (Exception e) {
            // NEVER log the OTP or SMTP credentials
            logger.error("Failed to send OTP email to {}. Error type: {}", toEmail, e.getClass().getSimpleName());
            throw new RuntimeException("Failed to send email");
        }
    }
}
