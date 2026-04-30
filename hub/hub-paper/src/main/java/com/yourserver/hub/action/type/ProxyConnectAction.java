package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;

public record ProxyConnectAction(String serverId) implements Action {
    @Override
    public ActionType type() {
        return ActionType.PROXY_CONNECT;
    }

    @Override
    public void execute(ActionContext context) {
        context.proxyService().connect(context.player(), serverId);
    }
}
