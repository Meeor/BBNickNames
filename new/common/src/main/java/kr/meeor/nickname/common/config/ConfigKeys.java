package kr.meeor.nickname.common.config;

public final class ConfigKeys {
    public static final String DEBUG = "debug";
    public static final String CLIENT_RENDER_ENABLED = "client-render.enabled";
    public static final String CLIENT_RENDER_REQUIRED = "client-render.required";
    public static final String CLIENT_RENDER_VERTICAL_OFFSET = "client-render.vertical-offset";
    public static final String CLIENT_RENDER_DEFAULT_COLOR = "client-render.default-color";
    public static final String CLIENT_RENDER_SELF_VISIBLE = "client-render.self-visible";
    public static final String MOD_CHECK_ENABLED = "mod-check.enabled";
    public static final String MOD_CHECK_ACTION = "mod-check.action";
    public static final String MOD_CHECK_TIMEOUT_TICKS = "mod-check.timeout-ticks";
    public static final String MOD_CHECK_PROBE_INTERVAL_TICKS = "mod-check.probe-interval-ticks";
    public static final String MOD_CHECK_EXPECTED_MOD_VERSION = "mod-check.expected-mod-version";
    public static final String MOD_CHECK_KICK_MESSAGE = "mod-check.kick-message";
    public static final String MOD_CHECK_PROTOCOL_MISMATCH_MESSAGE = "mod-check.protocol-mismatch-message";
    public static final String MOD_CHECK_MOD_VERSION_MISMATCH_MESSAGE = "mod-check.mod-version-mismatch-message";
    public static final String VANILLA_NAME_TAG_HIDE_MODE = "vanilla-name-tag.hide-mode";
    public static final String VANILLA_NAME_TAG_TEAM_NAME = "vanilla-name-tag.team-name";
    public static final String TEXT_NEWLINE_ESCAPE = "text.newline-escape";
    public static final String TEXT_MIN_VISIBLE_LENGTH = "text.min-visible-length";
    public static final String TEXT_MAX_VISIBLE_LENGTH = "text.max-visible-length";
    public static final String TEXT_NICKNAME_MAX_LINES = "text.nickname-max-lines";
    public static final String TEXT_PREFIX_MAX_LINES = "text.prefix-max-lines";
    public static final String TEXT_STATUS_MAX_LINES = "text.status-max-lines";
    public static final String TEXT_MAX_LINES = "text.max-lines";
    public static final String TEXT_ALLOW_SECTION_SIGN = "text.allow-section-sign";
    public static final String OVERHEAD_PREFIX_NICKNAME_SEPARATOR = "overhead.prefix-nickname-separator";
    public static final String TAB_ENABLED = "tab.enabled";
    public static final String TAB_LINE_SEPARATOR = "tab.line-separator";
    public static final String CHAT_ENABLED = "chat.enabled";
    public static final String CHAT_LINE_SEPARATOR = "chat.line-separator";
    public static final String EXTERNAL_SOURCES_REMOVE_ON_PLUGIN_DISABLE = "external-sources.remove-on-plugin-disable";

    private ConfigKeys() {
    }
}
