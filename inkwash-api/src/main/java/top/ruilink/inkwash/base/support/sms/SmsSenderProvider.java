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
package top.ruilink.inkwash.base.support.sms;

/**
 * Single SMS delivery exit declared by {@code base}. Deployments must provide a
 * bean whose {@link #isConfigured()} is {@code true} before the SMS code
 * endpoints are enabled; without one the API returns 503 rather than silently
 * claiming a code was sent.
 *
 * @author Dyllon
 * @since 0.5.2
 */
public interface SmsSenderProvider {

    boolean isConfigured();

    void send(String phone, String code);
}
