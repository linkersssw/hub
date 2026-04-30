package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;

public final class CloseMenuAction implements Action {
    @Override
    public ActionType type() {
        return ActionType.CLOSE_MENU;
    }

    @Override
    public void execute(ActionContext context) {
        context.player().closeInventory();
    }
}
