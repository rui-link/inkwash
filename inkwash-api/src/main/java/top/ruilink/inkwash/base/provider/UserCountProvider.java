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
package top.ruilink.inkwash.base.provider;

/**
 * Read-only user count provider, declared by {@code base} so upper modules can
 * ask for the registered-user total without importing {@code system}'s mapper
 * layer.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface UserCountProvider {

    /**
     * @return the number of non-deleted registered users
     */
    long countUsers();
}
