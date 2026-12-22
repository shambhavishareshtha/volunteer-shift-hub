package edu.sst.volunteershifthub.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class SignupMetrics {
    private static final Logger log = LoggerFactory.getLogger(SignupMetrics.class);
    private final Counter confirmed;

    SignupMetrics(MeterRegistry meters) {
        confirmed = meters.counter("vsh.signups.confirmed");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void observe(SignupService.SignupConfirmed event) {
        confirmed.increment();
        log.info("Confirmed sign-up {} for shift {}", event.signupId(), event.shiftId());
    }
}
