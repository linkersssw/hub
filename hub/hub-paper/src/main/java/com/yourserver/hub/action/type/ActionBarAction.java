package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;

public record ActionBarAction(String message) implements Action {
    @Override
    public ActionType type() {
        return ActionType.ACTIONBAR;
    }

    @Override
    public void execute(ActionContext context) {
        context.player().sendActionBar(context.messageService().renderConfigured(context.player(), message));
    }
}
