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

/**
 * Receives QR login confirmation events on the instance that holds the SSE
 * subscription. In a cluster the event arrives through Redis pub/sub; in
 * single-instance mode the publisher calls it directly.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface QrEventSink {

    /**
     * Pushes the CONFIRMED event to the local subscriber of {@code qrCodeId}, if
     * any, and completes the stream.
     */
    void deliverConfirmed(String qrCodeId);
}
