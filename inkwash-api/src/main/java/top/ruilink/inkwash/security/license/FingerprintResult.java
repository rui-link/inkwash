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
package top.ruilink.inkwash.security.license;

/**
 * Canonical hardware fingerprint plus a human-readable source description.
 *
 * @param fingerprint canonical, deterministic string consumed by
 *                    {@link HardwareFingerprinter#machineCode()}
 * @param source      what identifiers contributed (diagnostics only; not
 *                    hashed)
 * @param hasMac      whether at least one physical NIC contributed, so callers
 *                    can warn without enumerating the adapters again
 *
 * @author Dyllon
 * @since 0.5.1
 */
public record FingerprintResult(String fingerprint, String source, boolean hasMac) {

    /**
     * Machine code for exactly this sample. Callers that need both the code and the
     * diagnostics must use this method instead of calling
     * {@link HardwareFingerprinter#machineCode()} again, which enumerates the
     * adapters a second time and can disagree with {@link #source()} (review cmd
     * L-17).
     */
    public String machineCode() {
        return HardwareFingerprinter.machineCode(fingerprint);
    }
}
