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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.security.service;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * QR login event port. Exposes the SSE subscription and confirmation publish
 * entry points to the auth service and receives confirmation events on the
 * instance that holds the subscription. In a cluster the event arrives through
 * Redis pub/sub; in single-instance mode the publisher calls it directly.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface QrEventSink {

    /**
     * Subscribes to QR code login status pushes over SSE. Only subscribers
     * presenting the matching bound token may connect.
     *
     * @param qrCodeId the QR code ID
     * @param sseToken the subscription token issued when the QR code was generated
     * @return the SSE emitter carrying CONFIRMED or EXPIRED events
     */
    SseEmitter subscribeQrCode(String qrCodeId, String sseToken);

    /**
     * Publishes the QR code confirmed event, broadcasting it when a cluster
     * broadcaster is available and delivering locally otherwise.
     *
     * @param qrCodeId the QR code ID
     */
    void publishQrConfirmed(String qrCodeId);

    /**
     * Pushes the CONFIRMED event to the local subscriber of {@code qrCodeId}, if
     * any, and completes the stream.
     */
    void deliverConfirmed(String qrCodeId);
}
