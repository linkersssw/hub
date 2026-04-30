package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;
import org.bukkit.Sound;

public record SoundAction(
        Sound sound,
        float volume,
        float pitch
) implements Action {
    @Override
    public ActionType type() {
        return ActionType.SOUND;
    }

    @Override
    public void execute(ActionContext context) {
        context.player().playSound(context.player().getLocation(), sound, volume, pitch);
    }
}
