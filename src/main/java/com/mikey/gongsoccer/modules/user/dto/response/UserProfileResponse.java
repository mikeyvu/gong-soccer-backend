package com.mikey.gongsoccer.modules.user.dto.response;

// fullName and avatarUrl are null until the user has completed their profile.
// avatarUrl is a path on this backend (/uploads/avatars/...), and null without a photo.
public record UserProfileResponse(Long id, String email, String fullName, String avatarUrl) {
}
