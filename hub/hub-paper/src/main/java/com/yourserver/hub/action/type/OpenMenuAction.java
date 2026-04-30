package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;

public record OpenMenuAction(String menuId) implements Action {
    @Override
    public ActionType type() {
        return ActionType.OPEN_MENU;
    }

    @Override
    public void execute(ActionContext context) {
        context.menuActionHandler().open(context.player(), menuId);
    }
}
