package com.yourserver.hub.action;

@FunctionalInterface
interface ActionConstructor {
    Action create(ActionValueReader reader);
}
