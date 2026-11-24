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
package top.ruilink.inkwash.security.config;

import java.util.Properties;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import top.ruilink.inkwash.base.consts.AuthConsts;

/**
 * Fails fast when the optional OAuth2 configuration drifts away from the
 * contract shared by {@code SecurityConfig} and the shipped YAML.
 *
 * <p>
 * The callback is permitAll only on the OAuth filter chain; a mismatched
 * redirect URI or profile name would otherwise send GitHub's callback to the
 * catch-all denyAll chain and look like an unexplained 403 at runtime.
 */
@Component
@Profile(AuthConsts.OAUTH_PROFILE)
public class OAuthContractValidator implements InitializingBean {

    /** GitHub is the only shipped registration; see application-oauth.yaml. */
    static final String REDIRECT_URI_PROPERTY =
        "spring.security.oauth2.client.registration.github.redirect-uri";
    private static final String ON_PROFILE_PROPERTY = "spring.config.activate.on-profile";
    private static final String OAUTH_YAML = "application-oauth.yaml";

    private final Environment environment;

    public OAuthContractValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        validate(environment, new ClassPathResource(OAUTH_YAML));
    }

    /**
     * Validates the OAuth profile contract. Visible for tests so a deliberately
     * broken YAML or redirect URI can be exercised without booting the context.
     *
     * @param environment the active environment
     * @param oauthYaml   the profile-specific YAML resource
     * @throws IllegalStateException when the contract is broken
     */
    static void validate(Environment environment, Resource oauthYaml) {
        if (!environment.acceptsProfiles(Profiles.of(AuthConsts.OAUTH_PROFILE))
            && !StringUtils.hasText(environment.getProperty(REDIRECT_URI_PROPERTY))) {
            return;
        }

        String redirectUri = environment.getProperty(REDIRECT_URI_PROPERTY);
        if (!AuthConsts.OAUTH_REDIRECT_URI_TEMPLATE.equals(redirectUri)) {
            throw new IllegalStateException("[Inkwash] OAuth redirect URI contract mismatch: "
                + REDIRECT_URI_PROPERTY + " must be '" + AuthConsts.OAUTH_REDIRECT_URI_TEMPLATE + "' but was '"
                + redirectUri + "'. Update the YAML registration and the security matcher together.");
        }

        YamlPropertiesFactoryBean yamlReader = new YamlPropertiesFactoryBean();
        yamlReader.setResources(oauthYaml);
        Properties properties = yamlReader.getObject();
        String onProfile = properties == null ? null : properties.getProperty(ON_PROFILE_PROPERTY);
        if (!AuthConsts.OAUTH_PROFILE.equals(onProfile)) {
            throw new IllegalStateException("[Inkwash] OAuth profile contract mismatch: " + OAUTH_YAML + " "
                + ON_PROFILE_PROPERTY + " must be '" + AuthConsts.OAUTH_PROFILE + "' but was '" + onProfile
                + "'. The filter chain would be registered without its configuration.");
        }
    }
}
