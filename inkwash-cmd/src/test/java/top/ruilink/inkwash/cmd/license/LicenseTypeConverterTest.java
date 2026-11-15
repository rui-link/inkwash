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
package top.ruilink.inkwash.cmd.license;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Locale;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import picocli.CommandLine;

/**
 * Locale-independent license type parsing (review cmd L-14): in a Turkish
 * locale {@code "trial".toUpperCase()} becomes {@code "TRİAL"} and the command
 * used to reject a perfectly valid value.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("license 类型转换与默认 Locale 无关")
class LicenseTypeConverterTest {

    @Test
    @DisplayName("tr_TR 下 trial/permanent 仍可解析")
    void turkishLocaleStillAcceptsBothTypes() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            LicenseTypeConverter converter = new LicenseTypeConverter();

            assertEquals(LicenseData.LicenseType.TRIAL, converter.convert(" trial "));
            assertEquals(LicenseData.LicenseType.PERMANENT, converter.convert("PERMANENT"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    @DisplayName("未知类型给出允许值列表")
    void unknownTypeListsAllowedValues() {
        CommandLine.TypeConversionException ex = assertThrows(CommandLine.TypeConversionException.class,
            () -> new LicenseTypeConverter().convert("BOGUS"));

        assertEquals("Invalid license type 'BOGUS'. Allowed values: PERMANENT, TRIAL", ex.getMessage());
    }
}
