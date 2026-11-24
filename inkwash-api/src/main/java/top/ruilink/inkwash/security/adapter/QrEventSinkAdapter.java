/*
 * This file is part of Inkwash.
 * Copyright (C) 2026 ruilink team.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.security.adapter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.security.jwt.CredentialProperties;
import top.ruilink.inkwash.security.service.CaptchaService;
import top.ruilink.inkwash.security.service.QrEventBroadcaster;
import top.ruilink.inkwash.security.service.QrEventSink;

/**
 * SSE delivery adapter for QR login confirmations.
 *
 * <p>
 * The emitter map is node-local: the confirmation event is broadcast through
 * {@link QrEventBroadcaster} so whichever node holds the browser connection
 * performs the push. QR state itself stays in {@link CaptchaService}; this
 * adapter only adapts that state to SSE and Redis fan-out.
 * </p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Component
public class QrEventSinkAdapter implements QrEventSink {

    private static final String QR_EVENT_NAME = "qr";

    private final CaptchaService captchaService;
    private final QrTicketService qrTicketService;
    private final CredentialProperties credentialProperties;
    private final ObjectProvider<QrEventBroadcaster> qrEventBroadcaster;

    /** QR code login SSE subscriptions mapping qrCodeId to SseEmitter */
    private final Map<String, SseEmitter> qrEmitters = new ConcurrentHashMap<>();

    public QrEventSinkAdapter(CaptchaService captchaService, QrTicketService qrTicketService,
        CredentialProperties credentialProperties, ObjectProvider<QrEventBroadcaster> qrEventBroadcaster) {
        this.captchaService = captchaService;
        this.qrTicketService = qrTicketService;
        this.credentialProperties = credentialProperties;
        this.qrEventBroadcaster = qrEventBroadcaster;
    }

    /**
     * Subscribes to QR code login status pushes over SSE. Only subscribers
     * presenting the matching bound token may connect. An already confirmed code
     * returns a CONFIRMED stream that ends immediately and an invalidated code an
     * EXPIRED stream, otherwise the connection stays open until the QR code
     * validity expires.
     */
    @Override
    public SseEmitter subscribeQrCode(String qrCodeId, String sseToken) {
        long timeoutMillis = credentialProperties.getQrExpireMinutes() * 60_000L + 30_000L;
        SseEmitter emitter = createQrEmitter(timeoutMillis);
        if (!captchaService.checkSseToken(qrCodeId, sseToken)) {
            if (!captchaService.isQrCodeValid(qrCodeId)) {
                sendAndComplete(emitter, qrEvent("EXPIRED", null));
            } else {
                emitter.complete();
            }
            return emitter;
        }

        emitter.onCompletion(() -> qrEmitters.remove(qrCodeId, emitter));
        emitter.onError(_ -> qrEmitters.remove(qrCodeId, emitter));
        emitter.onTimeout(() -> {
            qrEmitters.remove(qrCodeId, emitter);
            sendAndComplete(emitter, qrEvent("EXPIRED", null));
        });

        SseEmitter previous = qrEmitters.put(qrCodeId, emitter);
        if (previous != null) {
            previous.complete();
        }

        String credential = captchaService.getQrToken(qrCodeId);
        if (credential != null) {
            sendAndComplete(emitter, qrEvent("CONFIRMED", qrTicketService.issue(qrCodeId, credential)));
        } else if (!captchaService.isQrCodeValid(qrCodeId)) {
            sendAndComplete(emitter, qrEvent("EXPIRED", null));
        }
        return emitter;
    }

    /**
     * Pushes the QR code confirmed event over SSE. In cluster mode the event is
     * broadcast; when no broadcaster is available or it fails, this instance
     * delivers locally.
     */
    @Override
    public void publishQrConfirmed(String qrCodeId) {
        String credential = captchaService.getQrToken(qrCodeId);
        if (credential == null) {
            return;
        }
        QrEventBroadcaster broadcaster = qrEventBroadcaster.getIfAvailable();
        if (broadcaster == null) {
            deliverConfirmed(qrCodeId);
            return;
        }
        try {
            broadcaster.publishConfirmed(qrCodeId);
        } catch (RuntimeException e) {
            log.warn("二维码确认事件广播失败，回退到本实例投递, qrCodeId={}, error={}", qrCodeId, e.getMessage());
            deliverConfirmed(qrCodeId);
        }
    }

    /**
     * Delivers the CONFIRMED event to a subscription held by this instance. Invoked
     * locally in Caffeine mode and from the Redis subscription in cluster mode.
     */
    @Override
    public void deliverConfirmed(String qrCodeId) {
        SseEmitter emitter = qrEmitters.get(qrCodeId);
        if (emitter == null || !qrEmitters.remove(qrCodeId, emitter)) {
            return;
        }
        String credential = captchaService.getQrToken(qrCodeId);
        if (credential == null) {
            emitter.complete();
            return;
        }
        sendAndComplete(emitter, qrEvent("CONFIRMED", qrTicketService.issue(qrCodeId, credential)));
    }

    /** SSE event payload, carrying only the ticket and never the token (H-FS-3) */
    Map<String, Object> qrPayload(String status, String ticket) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", status);
        if (ticket != null) {
            payload.put("ticket", ticket);
        }
        return payload;
    }

    /** Creates the SSE emitter, which tests can replace through a subclass */
    SseEmitter createQrEmitter(long timeoutMillis) {
        return new SseEmitter(timeoutMillis);
    }

    private SseEmitter.SseEventBuilder qrEvent(String status, String token) {
        return SseEmitter.event().name(QR_EVENT_NAME).data(qrPayload(status, token));
    }

    private void sendAndComplete(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException e) {
            log.debug("二维码SSE推送失败, 连接可能已断开, {}", e.getMessage());
        } finally {
            emitter.complete();
        }
    }
}
