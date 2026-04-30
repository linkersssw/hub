package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;

public record MessageAction(String message) implements Action {
    @Override
    public ActionType type() {
        return ActionType.MESSAGE;
    }

    @Override
    public void execute(ActionContext context) {
        context.messageService().sendConfigured(context.player(), message);
    }
}
