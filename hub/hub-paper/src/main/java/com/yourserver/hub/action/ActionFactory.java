package com.yourserver.hub.action;

import com.yourserver.hub.config.ConfigKeys;
import com.yourserver.hub.config.ConfigValidationCode;
import com.yourserver.hub.config.ConfigValidator;
import com.yourserver.hub.action.type.ActionBarAction;
import com.yourserver.hub.action.type.CloseMenuAction;
import com.yourserver.hub.action.type.ConsoleCommandAction;
import com.yourserver.hub.action.type.MessageAction;
import com.yourserver.hub.action.type.OpenMenuAction;
import com.yourserver.hub.action.type.PlayerCommandAction;
import com.yourserver.hub.action.type.PotionEffectAction;
import com.yourserver.hub.action.type.ProxyConnectAction;
import com.yourserver.hub.action.type.SoundAction;
import com.yourserver.hub.action.type.TitleAction;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ActionFactory {
    private static final int DEFAULT_TITLE_FADE_IN_TICKS = 10;
    private static final int DEFAULT_TITLE_STAY_TICKS = 40;
    private static final int DEFAULT_TITLE_FADE_OUT_TICKS = 10;
    private static final float DEFAULT_SOUND_VOLUME = 1.0F;
    private static final float DEFAULT_SOUND_PITCH = 1.0F;
    private static final int DEFAULT_POTION_AMPLIFIER = 0;
    private static final boolean DEFAULT_POTION_AMBIENT = false;
    private static final boolean DEFAULT_POTION_PARTICLES = true;
    private static final boolean DEFAULT_POTION_ICON = true;
    private static final int MAX_TITLE_TICKS = 20 * 60;
    private static final int MIN_POTION_DURATION_TICKS = 1;
    private static final int MAX_POTION_DURATION_TICKS = 20 * 60 * 60;
    private static final int MIN_POTION_AMPLIFIER = 0;
    private static final int MAX_POTION_AMPLIFIER = 255;
    private static final float MIN_SOUND_VALUE = 0.0F;
    private static final float MAX_SOUND_VALUE = 10.0F;

    private final Map<ActionType, ActionConstructor> constructors;

    public ActionFactory() {
        EnumMap<ActionType, ActionConstructor> registry = new EnumMap<>(ActionType.class);
        registry.put(ActionType.MESSAGE, this::message);
        registry.put(ActionType.TITLE, this::title);
        registry.put(ActionType.ACTIONBAR, this::actionbar);
        registry.put(ActionType.SOUND, this::sound);
        registry.put(ActionType.PLAYER_COMMAND, this::playerCommand);
        registry.put(ActionType.CONSOLE_COMMAND, this::consoleCommand);
        registry.put(ActionType.OPEN_MENU, this::openMenu);
        registry.put(ActionType.CLOSE_MENU, this::closeMenu);
        registry.put(ActionType.PROXY_CONNECT, this::proxyConnect);
        registry.put(ActionType.POTION_EFFECT, this::potionEffect);
        this.constructors = Map.copyOf(registry);
    }

    public Optional<Action> create(ActionType type, ActionValueReader reader, ConfigValidator validator) {
        ActionConstructor constructor = constructors.get(type);
        if (constructor == null) {
            validator.error(reader.file(), reader.path(), ConfigValidationCode.INVALID_VALUE,
                    "unsupported action type: " + type);
            return Optional.empty();
        }
        return Optional.of(constructor.create(reader));
    }

    private Action message(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(ConfigKeys.Action.TYPE, ConfigKeys.Action.MESSAGE));
        return new MessageAction(reader.requiredMiniMessage(ConfigKeys.Action.MESSAGE));
    }

    private Action title(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(
                ConfigKeys.Action.TYPE,
                ConfigKeys.Action.TITLE,
                ConfigKeys.Action.SUBTITLE,
                ConfigKeys.Action.FADE_IN,
                ConfigKeys.Action.STAY,
                ConfigKeys.Action.FADE_OUT
        ));
        return new TitleAction(
                reader.requiredMiniMessage(ConfigKeys.Action.TITLE),
                reader.optionalMiniMessage(ConfigKeys.Action.SUBTITLE, ""),
                reader.optionalInt(ConfigKeys.Action.FADE_IN, DEFAULT_TITLE_FADE_IN_TICKS, 0, MAX_TITLE_TICKS),
                reader.optionalInt(ConfigKeys.Action.STAY, DEFAULT_TITLE_STAY_TICKS, 0, MAX_TITLE_TICKS),
                reader.optionalInt(ConfigKeys.Action.FADE_OUT, DEFAULT_TITLE_FADE_OUT_TICKS, 0, MAX_TITLE_TICKS)
        );
    }

    private Action actionbar(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(ConfigKeys.Action.TYPE, ConfigKeys.Action.MESSAGE));
        return new ActionBarAction(reader.requiredMiniMessage(ConfigKeys.Action.MESSAGE));
    }

    private Action sound(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(
                ConfigKeys.Action.TYPE,
                ConfigKeys.Action.SOUND,
                ConfigKeys.Action.VOLUME,
                ConfigKeys.Action.PITCH
        ));
        return new SoundAction(
                reader.requiredSound(ConfigKeys.Action.SOUND),
                reader.optionalFloat(ConfigKeys.Action.VOLUME, DEFAULT_SOUND_VOLUME, MIN_SOUND_VALUE, MAX_SOUND_VALUE),
                reader.optionalFloat(ConfigKeys.Action.PITCH, DEFAULT_SOUND_PITCH, MIN_SOUND_VALUE, MAX_SOUND_VALUE)
        );
    }

    private Action playerCommand(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(ConfigKeys.Action.TYPE, ConfigKeys.Action.COMMAND));
        return new PlayerCommandAction(reader.requiredString(ConfigKeys.Action.COMMAND));
    }

    private Action consoleCommand(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(ConfigKeys.Action.TYPE, ConfigKeys.Action.COMMAND));
        return new ConsoleCommandAction(reader.requiredString(ConfigKeys.Action.COMMAND));
    }

    private Action openMenu(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(ConfigKeys.Action.TYPE, ConfigKeys.Action.MENU));
        return new OpenMenuAction(reader.requiredId(ConfigKeys.Action.MENU));
    }

    private Action closeMenu(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(ConfigKeys.Action.TYPE));
        return new CloseMenuAction();
    }

    private Action proxyConnect(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(ConfigKeys.Action.TYPE, ConfigKeys.Action.SERVER));
        return new ProxyConnectAction(reader.requiredId(ConfigKeys.Action.SERVER));
    }

    private Action potionEffect(ActionValueReader reader) {
        reader.rejectUnknownFields(Set.of(
                ConfigKeys.Action.TYPE,
                ConfigKeys.Action.EFFECT,
                ConfigKeys.Action.DURATION,
                ConfigKeys.Action.AMPLIFIER,
                ConfigKeys.Action.AMBIENT,
                ConfigKeys.Action.PARTICLES,
                ConfigKeys.Action.ICON
        ));
        return new PotionEffectAction(
                reader.requiredPotionEffect(ConfigKeys.Action.EFFECT),
                reader.requiredInt(ConfigKeys.Action.DURATION, MIN_POTION_DURATION_TICKS, MAX_POTION_DURATION_TICKS),
                reader.optionalInt(ConfigKeys.Action.AMPLIFIER, DEFAULT_POTION_AMPLIFIER,
                        MIN_POTION_AMPLIFIER, MAX_POTION_AMPLIFIER),
                reader.optionalBoolean(ConfigKeys.Action.AMBIENT, DEFAULT_POTION_AMBIENT),
                reader.optionalBoolean(ConfigKeys.Action.PARTICLES, DEFAULT_POTION_PARTICLES),
                reader.optionalBoolean(ConfigKeys.Action.ICON, DEFAULT_POTION_ICON)
        );
    }
}
