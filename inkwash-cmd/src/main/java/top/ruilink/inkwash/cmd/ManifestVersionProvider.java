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
package top.ruilink.inkwash.cmd;

import java.io.IOException;
import java.io.InputStream;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

import picocli.CommandLine.IVersionProvider;

/**
 * Reads the implementation version from the jar manifest instead of the
 * hard-coded "1.0.0" that used to disagree with the pom version (cmd review
 * #10): support reports then carried a version that did not exist.
 *
 * <p>
 * The maven-jar-plugin embeds
 * {@code Implementation-Version: ${project.version}} into
 * {@code META-INF/MANIFEST.MF} (see pom.xml). Resolution order: the class
 * loading package first, then the manifest resource directly (needed when the
 * classes dir has no jar manifest, e.g. {@code mvn test}), then "unknown".
 *
 * @author Dyllon
 * @since 0.5.1
 */
public class ManifestVersionProvider implements IVersionProvider {

    @Override
    public String[] getVersion() {
        String version = LicenseCommand.class.getPackage() != null
            ? LicenseCommand.class.getPackage().getImplementationVersion()
            : null;
        if (version == null || version.isBlank()) {
            version = readFromManifestResource();
        }
        return new String[] { version != null && !version.isBlank() ? version : "unknown" };
    }

    private static String readFromManifestResource() {
        try (InputStream in = ManifestVersionProvider.class.getResourceAsStream("/META-INF/MANIFEST.MF")) {
            if (in == null) {
                return null;
            }
            Manifest manifest = new Manifest(in);
            String value = manifest.getMainAttributes().getValue(Attributes.Name.IMPLEMENTATION_VERSION);
            return value != null && !value.isBlank() ? value : null;
        } catch (IOException e) {
            return null;
        }
    }
}
