package com.mikey.gongsoccer.modules.game.repository;

import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.entity.GameRegistrationEntity;

// A past game with one member's REGISTERED row, or null if they had no spot
public record PastGameRow(GameEntity game, GameRegistrationEntity registration) {
}
