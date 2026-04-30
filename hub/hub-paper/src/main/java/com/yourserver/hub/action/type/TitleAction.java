package com.yourserver.hub.action.type;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;

import java.time.Duration;

public record TitleAction(
        String title,
        String subtitle,
        int fadeInTicks,
        int stayTicks,
        int fadeOutTicks
) implements Action {
    private static final long TICK_MILLIS = 50L;

    @Override
    public ActionType type() {
        return ActionType.TITLE;
    }

    @Override
    public void execute(ActionContext context) {
        Component renderedTitle = context.messageService().renderConfigured(context.player(), title);
        Component renderedSubtitle = context.messageService().renderConfigured(context.player(), subtitle);
        Title.Times times = Title.Times.times(
                Duration.ofMillis(fadeInTicks * TICK_MILLIS),
                Duration.ofMillis(stayTicks * TICK_MILLIS),
                Duration.ofMillis(fadeOutTicks * TICK_MILLIS)
        );
        context.player().showTitle(Title.title(renderedTitle, renderedSubtitle, times));
    }
}
