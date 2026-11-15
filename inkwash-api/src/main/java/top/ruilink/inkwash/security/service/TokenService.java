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

import top.ruilink.inkwash.base.api.view.AccountView;

/**
 * Token service responsible for generating, refreshing and revoking JWT tokens.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface TokenService {

    /**
     * Generates an access token and a refresh token.
     * 
     * @param userId   the user ID
     * @param identity the login identity, such as username or phone number
     * @param authType the authentication type
     * @return an AccountView carrying the tokens
     */
    AccountView generateTokens(Long userId, String identity, Integer authType);

    /**
     * Refreshes the access token.
     * 
     * @param refreshToken the refresh token
     * @return the new token pair
     */
    AccountView refreshTokens(String refreshToken);

    /**
     * Revokes a token on logout.
     * 
     * @param accessToken the access token
     */
    void revokeToken(String accessToken);

    /**
     * Revokes the whole refresh token family the given refresh token belongs to, so
     * no token derived from it can mint a new pair.
     *
     * @param refreshToken the refresh token; malformed tokens are ignored
     */
    void revokeFamily(String refreshToken);

    /**
     * Checks whether a token has been revoked.
     * 
     * @param token the token
     * @return true when revoked, false when valid
     */
    boolean isTokenRevoked(String token);

    /**
     * Revokes every refresh family and active access token minted for the user.
     *
     * @param userId the user ID
     */
    void revokeAllForUser(Long userId);

    /**
     * Checks whether the given access token id has been revoked for its owner, e.g.
     * by {@link #revokeAllForUser(Long)}.
     *
     * @param userId the owner's user ID
     * @param jti    the access token id
     * @return true when revoked, false when valid
     */
    boolean isAccessJtiRevoked(Long userId, String jti);

    /**
     * Extracts the user ID from a token.
     * 
     * @param token the access token
     * @return the user ID
     */
    Long extractUserId(String token);
}
