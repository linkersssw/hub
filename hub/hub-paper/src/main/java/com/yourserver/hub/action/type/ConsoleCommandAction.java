package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;

public record ConsoleCommandAction(String command) implements Action {
    @Override
    public ActionType type() {
        return ActionType.CONSOLE_COMMAND;
    }

    @Override
    public void execute(ActionContext context) {
        String resolved = context.messageService().resolveText(context.player(), command).trim();
        String commandLine = resolved.startsWith("/") ? resolved.substring(1) : resolved;
        context.consoleCommandHandler().dispatch(commandLine);
    }
}
