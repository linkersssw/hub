package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;

public record PlayerCommandAction(String command) implements Action {
    @Override
    public ActionType type() {
        return ActionType.PLAYER_COMMAND;
    }

    @Override
    public void execute(ActionContext context) {
        context.player().performCommand(resolveCommand(context));
    }

    private String resolveCommand(ActionContext context) {
        String resolved = context.messageService().resolveText(context.player(), command).trim();
        return resolved.startsWith("/") ? resolved.substring(1) : resolved;
    }
}
