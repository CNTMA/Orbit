package dev.orbitvisual.gui;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelSummary;
import ru.vidtu.ias.config.IASStorage;
import ru.vidtu.ias.screen.AccountScreen;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class OrbitTitleMenu {
    private static final AtlasFont REGULAR = new AtlasFont("mainmenu/sf_regular");
    private static final AtlasFont MEDIUM = new AtlasFont("mainmenu/sf_medium");
    private static final AtlasFont BOLD = new AtlasFont("mainmenu/sf_bold");
    private static final AtlasFont ICON = new AtlasFont("mainmenu/main_menu_icons");
    private static final Identifier BACKGROUND = texture("sky_background");
    private static final int BLUE = 0xff8dc5fd;
    private static final int NAVY = 0xff040e2a;
    private static final int WHITE = 0xfffcfefe;
    private record Card(String title, String icon, Identifier image, int center) {}
    private static final Card[] CARDS = {
            new Card("Одиночная игра", "l", texture("card_single"), 630),
            new Card("Сетевая игра", "m", texture("card_online"), 960),
            new Card("Аккаунты", "n", texture("card_accounts"), 1290)
    };
    private record Footer(String title, String icon, int x, int width, int iconX, int textX) {}
    private static final Footer[] FOOTER = {
            new Footer("Настройки", "o", 758, 124, 778, 794),
            new Footer("Меню клиента", "p", 894, 161, 914, 932),
            new Footer("Выход", "q", 1068, 97, 1091, 1107)
    };

    private final Screen owner;
    private final Minecraft client;
    private User session;
    private String name;
    private Supplier<PlayerSkin> skin;
    private final Button[] buttons = new Button[7];
    private final float[] hover = new float[7];
    private final float[] open = {0, 1, 0};
    private String world = "Создай новый мир";
    private String server = "Список серверов";
    private Component multiplayerDisabled;
    private int selected = 1;
    private long opened = System.nanoTime(), lastFrame = opened, closing;
    private Runnable pending;
    private float scale, offsetX, offsetY;
    private CompletableFuture<?> metadata;

    public OrbitTitleMenu(Screen owner, Minecraft client) {
        this.owner = owner;
        this.client = client;
        refreshProfile();
    }

    private void refreshProfile() {
        if (session == client.getUser()) return;
        session = client.getUser();
        name = session.getName();
        skin = client.getSkinManager().createLookup(client.getGameProfile(), false);
        if (buttons[6] != null) {
            buttons[6].setMessage(Component.literal("Профиль " + name));
            updateBounds();
        }
    }

    public void init(Consumer<Button> register, Component disabledReason) {
        multiplayerDisabled = disabledReason;
        scale = Math.min(owner.width / 1920f, owner.height / 1080f);
        offsetX = (owner.width - 1920 * scale) / 2;
        offsetY = (owner.height - 1080 * scale) / 2;
        for (int i = 0; i < buttons.length; i++) {
            int index = i;
            String label = i < 3 ? CARDS[i].title : i < 6 ? FOOTER[i - 3].title : "Профиль " + name;
            Button button = Button.builder(Component.literal(label), b -> choose(index)).build();
            buttons[i] = button;
            register.accept(button);
        }
        buttons[1].active = disabledReason == null;
        if (disabledReason != null) buttons[1].setTooltip(Tooltip.create(disabledReason));
        updateBounds();
        if (metadata == null) refreshMetadata();
    }

    public void reopen() {
        opened = lastFrame = System.nanoTime();
        pending = null;
        refreshProfile();
        // A world may have been played or the server list edited since the last visit.
        if (metadata != null && metadata.isDone()) refreshMetadata();
    }

    private void refreshMetadata() {
        var storage = client.getLevelSource();
        var worlds = CompletableFuture.supplyAsync(() -> {
            try { return storage.findLevelCandidates(); }
            catch (LevelStorageException e) { throw new CompletionException(e); }
        }).thenCompose(storage::loadLevelSummaries).thenApply(levels -> levels.stream()
                .max(Comparator.comparingLong(LevelSummary::getLastPlayed))
                .map(level -> level.getLevelName() + " · " + lastPlayed(level.getLastPlayed()))
                .orElse("Создай новый мир")).thenAcceptAsync(label -> world = label, client);
        var servers = CompletableFuture.supplyAsync(() -> {
            ServerList list = new ServerList(client);
            list.load();
            return list.size() == 0 ? "Список серверов" : list.get(0).name;
        }).thenAcceptAsync(label -> server = label, client);
        metadata = CompletableFuture.allOf(worlds, servers).exceptionally(error -> {
            OrbitVisual.LOGGER.debug("Unable to read title menu summaries", error);
            return null;
        });
    }

    private static String lastPlayed(long epochMillis) {
        long hours = Math.max(0, System.currentTimeMillis() - epochMillis) / 3_600_000;
        if (hours == 0) return "недавно";
        return hours < 24 ? hours + " ч назад" : hours / 24 + " д назад";
    }

    private void choose(int index) {
        if (pending != null) return;
        closing = System.nanoTime();
        pending = switch (index) {
            case 0 -> () -> client.gui.setScreen(new SelectWorldScreen(owner));
            case 1 -> () -> client.gui.setScreen(client.options.skipMultiplayerWarning
                    ? new JoinMultiplayerScreen(owner) : new SafetyScreen(owner));
            case 2, 6 -> () -> client.gui.setScreen(new AccountScreen(owner));
            case 3 -> () -> client.gui.setScreen(new OptionsScreen(owner, client.options));
            case 4 -> () -> client.gui.setScreen(OrbitVisual.clickGui(owner));
            case 5 -> client::stop;
            default -> throw new IllegalArgumentException("Menu button " + index);
        };
    }

    public void tick() {
        refreshProfile();
        if (pending == null || System.nanoTime() - closing < 280_000_000L) return;
        Runnable navigate = pending;
        pending = null;
        if (client.gui.screen() == owner) navigate.run();
    }

    private static Identifier texture(String name) { return OrbitVisual.id("textures/mainmenu/" + name + ".png"); }

    static TextureSetup backdropTexture() { return OrbitGraphics.texture(BACKGROUND, FilterMode.LINEAR); }

    static void drawBackground(GuiGraphicsExtractor graphics, int width, int height) {
        float cover = Math.max(width / 1672f, height / 941f);
        float w = 1672 * cover, h = 941 * cover;
        var g = new OrbitGraphics(graphics, 0, 0, 1, 1, TextureSetup.noTexture(), BLUE, NAVY);
        image(g, RenderPipelines.GUI_TEXTURED, BACKGROUND, (width - w) / 2, (height - h) / 2, w, h);
        graphics.fill(0, 0, width, height, 0x9007111d);
    }

    private static void image(OrbitGraphics g, RenderPipeline pipeline, Identifier id, float x, float y, float w, float h) {
        g.element(pipeline, OrbitGraphics.texture(id, FilterMode.LINEAR), x, y, w, h,
                vertices -> g.quad(vertices, x, y, w, h, 0, 0, 1, 1, 0xffffffff));
    }

    private float pillX() { return 1789 - MEDIUM.width(name, 13.2f) + offsetX / scale; }
    private float pillWidth() { return 75 + MEDIUM.width(name, 13.2f); }

    private void updateBounds() {
        for (int i = 0; i < CARDS.length; i++) {
            float w = 300 + 20 * open[i], h = 400 + 28 * open[i];
            bounds(i, CARDS[i].center - w / 2, 556 - h / 2, w, h);
        }
        for (int i = 0; i < FOOTER.length; i++) bounds(i + 3, FOOTER[i].x, 806, FOOTER[i].width, 42);
        bounds(6, pillX(), 40 - offsetY / scale, pillWidth(), 37);
    }

    private void bounds(int i, float x, float y, float w, float h) {
        int left = Math.round(offsetX + x * scale), top = Math.round(offsetY + y * scale);
        buttons[i].setRectangle(Math.round(offsetX + (x + w) * scale) - left,
                Math.round(offsetY + (y + h) * scale) - top, left, top);
    }

    public void draw(GuiGraphicsExtractor graphics, int mx, int my) {
        long now = System.nanoTime();
        float dt = Math.min(.12f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        float ms = (now - opened) / 1e6f;
        boolean keyboard = client.getLastInputType().isKeyboard();
        for (int i = 0; i < buttons.length; i++) {
            Button button = buttons[i];
            boolean hot = keyboard ? button.isFocused() : button.isMouseOver(mx, my);
            hover[i] = Motion.approach(hover[i], hot ? 1 : 0, dt, 18);
            if (hot && i < CARDS.length && pending == null) selected = i;
        }
        for (int i = 0; i < open.length; i++) open[i] = Motion.approach(open[i], i == selected ? 1 : 0, dt, 17);
        updateBounds();
        drawBackground(graphics, owner.width, owner.height);
        var g = new OrbitGraphics(graphics, offsetX, offsetY, scale, 1, TextureSetup.noTexture(), BLUE, NAVY);
        for (int i = 0; i < CARDS.length; i++) drawCard(g, i);
        var head = reveal(g, ms, 0);
        float edgeX = offsetX / scale, edgeY = offsetY / scale;
        head.icon(0, 52 - edgeX, 35 - edgeY, 38, 0xff000000 | OrbitVisual.theme().selected().accent);
        BOLD.draw(head, "OrbitVisual", 96 - edgeX, 54 - edgeY, 14, WHITE);
        float px = pillX(), py = 40 - edgeY;
        head.round(px, py, pillWidth(), 37, 10, ARGB.srgbLerp(hover[6], 0xe50a0e10, 0xfa2e3b46));
        head.face(skin.get().body().texturePath(), px + 6, py + 6, 25);
        MEDIUM.draw(head, name, px + 43, py + 19, 13.2f, WHITE);
        ICON.centered(head, "s", px + pillWidth() - 17, py + 19, 10, 0xffa0a9b0);
        BOLD.centered(reveal(g, ms, 70), "С возвращением, " + name, 960, 254, 31, WHITE);
        REGULAR.centered(reveal(g, ms, 140), "Выбери, с чего начать", 960, 289, 14.2f, 0xffd0dce5);
        for (int i = 0; i < FOOTER.length; i++) {
            Footer f = FOOTER[i];
            var row = reveal(g, ms, 200 + 50 * i);
            int fill = i == 2 ? ARGB.srgbLerp(hover[i + 3], 0xff955f5f, 0xffb87575)
                    : ARGB.srgbLerp(hover[i + 3], 0xe80f1316, 0xff303c47);
            row.round(f.x, 806, f.width, 42, 12, fill);
            ICON.centered(row, f.icon, f.iconX, 827, 15, WHITE);
            MEDIUM.draw(row, f.title, f.textX, 827, 14, WHITE);
        }
        MEDIUM.centered(reveal(g, ms, 300), "designed by del1very", 960, 1047 + edgeY, 16, 0xe7dbe7f0);
        float shade = 1 - Motion.out(ms / 700);
        if (pending != null) shade = Math.max(shade, .92f * Motion.ease((now - closing) / 280_000_000f));
        if (shade > .003f) graphics.fill(0, 0, owner.width, owner.height, ARGB.color(Math.round(255 * shade), 0));
    }

    private static OrbitGraphics reveal(OrbitGraphics g, float ms, float delay) {
        float t = Motion.out((ms - delay) / 520);
        return g.transform(0, 0, 0, 12 * (1 - t), 1, t);
    }

    private void drawCard(OrbitGraphics g, int i) {
        Card card = CARDS[i];
        float t = open[i], w = 300 + 20 * t, h = 400 + 28 * t;
        float left = card.center - w / 2, bottom = 556 + h / 2;
        image(g, OrbitGraphics.MENU_CARD, card.image, left, bottom - h, w, h);
        float iconY = bottom - 122 - 58 * t;
        g.round(left + 20, iconY, 40, 40, 10, ARGB.srgbLerp(t, 0x46b1bbc2, BLUE));
        ICON.centered(g, card.icon, left + 40, iconY + 20, 18, ARGB.srgbLerp(t, WHITE, NAVY));
        MEDIUM.draw(g, card.title, left + 20, bottom - 53 - 58 * t, 22.6f, WHITE);
        String sub = i == 0 ? world : i == 1 ? server : name + " · Сохранено: " + IASStorage.ACCOUNTS.size();
        if (i == 1 && multiplayerDisabled != null) sub = multiplayerDisabled.getString();
        REGULAR.draw(g, REGULAR.fit(sub, 13, w - 40), left + 20, bottom - 28 - 58 * t, 13, 0xffd0d2d6);
        if (t <= .01f) return;
        var cta = g.transform(0, 0, 0, 0, 1, t);
        int fill = buttons[i].active ? ARGB.srgbLerp(hover[i], BLUE, 0xffaad4ff) : 0xff899399;
        cta.round(left + 20, bottom - 60, w - 40, 40, 10, fill);
        MEDIUM.centered(cta, i == 2 ? "Открыть" : "Играть", card.center - 11, bottom - 40, 14.5f, NAVY);
        ICON.centered(cta, "r", card.center + 29 + 2 * hover[i], bottom - 40, 14, NAVY);
    }

}
