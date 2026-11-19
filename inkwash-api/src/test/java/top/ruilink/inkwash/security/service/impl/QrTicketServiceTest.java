package top.ruilink.inkwash.security.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import top.ruilink.inkwash.base.service.InMemoryCacheService;

/**
 * Single-use QR login ticket issue and exchange unit tests.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class QrTicketServiceTest {

    private final InMemoryCacheService cache = new InMemoryCacheService();

    @Test
    @DisplayName("issue creates a ticket exchangeable exactly once")
    void issue_ExchangeOnce() {
        QrTicketService service = new QrTicketService(cache);
        String ticket = service.issue("qr-1", "access:refresh");

        assertNotNull(ticket);
        QrTicketService.Ticket first = service.exchange(ticket);
        assertNotNull(first);
        assertEquals("qr-1", first.qrCodeId());
        assertEquals("access:refresh", first.credential());

        assertNull(service.exchange(ticket), "ticket must be single-use");
    }

    @Test
    @DisplayName("issue is idempotent for the same qrCodeId with the same credential")
    void issue_Idempotent() {
        QrTicketService service = new QrTicketService(cache);
        String first = service.issue("qr-1", "access:refresh");
        String second = service.issue("qr-1", "access:refresh");
        assertEquals(first, second);
    }

    @Test
    @DisplayName("rotated credential issues a fresh ticket for the same qrCodeId")
    void issue_RotatedCredential() {
        QrTicketService service = new QrTicketService(cache);
        String first = service.issue("qr-1", "access:refresh");
        String second = service.issue("qr-1", "access2:refresh2");
        assertNotEquals(first, second);
    }

    @Test
    @DisplayName("expired ticket cannot be exchanged")
    void exchange_ExpiredTicket() {
        QrTicketService service = new QrTicketService(cache, -1);
        String ticket = service.issue("qr-1", "access:refresh");
        assertNull(service.exchange(ticket));
    }

    @Test
    @DisplayName("unknown ticket cannot be exchanged")
    void exchange_UnknownTicket() {
        QrTicketService service = new QrTicketService(cache);
        assertNull(service.exchange("no-such-ticket"));
    }

    @Test
    @DisplayName("exchanging a valid ticket also invalidates the issue mapping")
    void exchangeClearsIssuedMapping() {
        QrTicketService service = new QrTicketService(cache);
        String ticket = service.issue("qr-1", "access:refresh");
        assertNotNull(service.exchange(ticket));
        // after single use, a second issue attempt must mint a new ticket, not the dead
        // one
        String fresh = service.issue("qr-1", "access:refresh");
        assertNotEquals(ticket, fresh);
    }

    @Test
    @DisplayName("实例 A 确认签发，实例 B 兑换成功（多实例验收）")
    void ticketIssuedOnOneInstance_exchangedOnAnother() {
        QrTicketService instanceA = new QrTicketService(cache);
        QrTicketService instanceB = new QrTicketService(cache);

        String ticket = instanceA.issue("qr-1", "access:refresh");

        QrTicketService.Ticket exchanged = instanceB.exchange(ticket);
        assertNotNull(exchanged);
        assertEquals("access:refresh", exchanged.credential());
        assertNull(instanceA.exchange(ticket), "兑换后任何实例都不能再次兑换");
    }

    @Test
    @DisplayName("票据与映射都带 TTL，不会无界增长")
    void ticketsCarryTtl() {
        QrTicketService service = new QrTicketService(cache);
        String ticket = service.issue("qr-1", "access:refresh");

        assertEquals(Duration.ofSeconds(QrTicketService.DEFAULT_TTL_SECONDS), cache.expiryOf(ticketKey(ticket)));
    }

    @Test
    @DisplayName("concurrent issue with same credential returns one ticket")
    void concurrentIssue_SameCredential_Idempotent() throws Exception {
        QrTicketService service = new QrTicketService(cache);
        int threads = 8;
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(threads);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ConcurrentLinkedQueue<String> issued = new java.util.concurrent.ConcurrentLinkedQueue<>();
        java.util.List<Thread> workers = new java.util.ArrayList<>();

        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                ready.countDown();
                try {
                    start.await();
                    issued.add(service.issue("qr-1", "access:refresh"));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            t.start();
            workers.add(t);
        }

        org.junit.jupiter.api.Assertions.assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
        start.countDown();
        for (Thread t : workers) {
            t.join(10000);
        }
        org.junit.jupiter.api.Assertions.assertFalse(workers.stream().anyMatch(Thread::isAlive));
        org.junit.jupiter.api.Assertions.assertEquals(1, new java.util.HashSet<>(issued).size());
        String ticket = issued.iterator().next();
        assertNotNull(service.exchange(ticket));
        assertNull(service.exchange(ticket));
    }

    private static String ticketKey(String ticket) {
        return QrTicketService.TICKET_PREFIX + ticket;
    }
}
