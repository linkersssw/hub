package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public record PotionEffectAction(
        PotionEffectType effectType,
        int durationTicks,
        int amplifier,
        boolean ambient,
        boolean particles,
        boolean icon
) implements Action {
    @Override
    public ActionType type() {
        return ActionType.POTION_EFFECT;
    }

    @Override
    public void execute(ActionContext context) {
        context.player().addPotionEffect(new PotionEffect(effectType, durationTicks, amplifier, ambient, particles, icon));
    }
}
