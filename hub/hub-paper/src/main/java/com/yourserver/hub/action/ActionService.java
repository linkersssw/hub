package com.yourserver.hub.action;

import com.yourserver.hub.config.ConfigValidator;

import java.util.List;

public final class ActionService {
    private final ActionParser parser;

    public ActionService() {
        this.parser = new ActionParser(new ActionFactory());
    }

    public List<Action> parseActions(String file, String displayPath, List<?> entries, ConfigValidator validator) {
        return parser.parseList(file, displayPath, entries, validator);
    }

    public void executeAll(List<Action> actions, ActionContext context) {
        for (Action action : actions) {
            action.execute(context);
        }
    }
}
