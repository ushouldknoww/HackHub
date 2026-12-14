package it.unicam.hackhub.model.dto.response;

import it.unicam.hackhub.model.User;

/** Public participant information used to find someone to invite; deliberately excludes the email address. */
public record UserSummary(Long id, String username, String name, String surname) {
    public static UserSummary from(User user) {
        return new UserSummary(user.getId(), user.getUsername().getValue(), user.getName(), user.getSurname());
    }
}
