package com.paylink.paylink_api.billpay;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.PriorityBlockingQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/** Invoker of the Command pattern: holds retry commands and runs those that are due. */
public class RetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(RetryScheduler.class);

    private final PriorityBlockingQueue<RetryCommand> queue =
            new PriorityBlockingQueue<>(16, Comparator.comparing(RetryCommand::dueAt));
    private final Clock clock;

    public RetryScheduler(Clock clock) {
        this.clock = clock;
    }

    public void schedule(RetryCommand command) {
        queue.add(command);
    }

    public List<String> pending() {
        List<RetryCommand> copy = new ArrayList<>(queue);
        copy.sort(Comparator.comparing(RetryCommand::dueAt));
        return copy.stream().map(c -> c.dueAt() + " " + c.describe()).toList();
    }

    /** Runs every command due at or before now; returns how many ran. */
    public int runDue(Instant now) {
        int ran = 0;
        RetryCommand next;
        while ((next = queue.peek()) != null && !next.dueAt().isAfter(now)) {
            RetryCommand command = queue.poll();
            if (command == null) {
                break;
            }
            try {
                command.execute();
            } catch (RuntimeException e) {
                log.warn("Retry {} failed: {}", command.describe(), e.getMessage());
            }
            ran++;
        }
        return ran;
    }

    @Scheduled(fixedDelayString = "${paylink.payments.retry-tick:5s}")
    public void tick() {
        runDue(clock.instant());
    }
}
