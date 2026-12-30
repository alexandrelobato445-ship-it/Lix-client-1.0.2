package leaks;

import java.io.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.scoreboard.*;
import net.minecraft.util.*;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

@Mod(modid = "leaksclient", name = "Leaks Client", version = "1.0.2", clientSideOnly = true)
public class LeaksClient {
    static final Minecraft mc = Minecraft.getMinecraft();
    static final String[] MODS = {"FPS", "CPS", "Ping", "ToggleSprint", "Freelook", "TNT Timer",
            "NoHurtCam", "FullBright", "Sem fundo no chat"};
    static final String[] TIMES = {"Servidor", "Dia", "Entardecer", "Noite"};
    static final String[] COLORS = {"Preto", "Branco", "Vermelho", "Verde", "Azul", "Amarelo", "Roxo", "Ciano"};
    static final int[] RGB = {0x000000, 0xFFFFFF, 0xFF3333, 0x33FF55, 0x3377FF, 0xFFDD33, 0xAA44FF, 0x33FFFF};
    static final Properties cfg = new Properties();
    static File file;

    final KeyBinding menuKey = new KeyBinding("Menu", Keyboard.KEY_RSHIFT, "Leaks Client");
    final KeyBinding lookKey = new KeyBinding("Freelook", Keyboard.KEY_R, "Leaks Client");
    final List<Long> left = new ArrayList<Long>(), right = new ArrayList<Long>();
    boolean looking, openMenu, sprinting, bright;
    float camYaw, camPitch, yaw, pitch, prevYaw, prevPitch, oldGamma;
    int oldView;

    static int num(String k, int def) {
        try { return Integer.parseInt(cfg.getProperty(k)); } catch (Exception e) { return def; }
    }
    static boolean on(int i) { return num("mod" + i, 1) == 1; }
    static void set(String k, int v) { cfg.setProperty(k, "" + v); }
    static void save() {
        try (OutputStream o = new FileOutputStream(file)) { cfg.store(o, "Leaks Client"); }
        catch (IOException e) { e.printStackTrace(); }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        file = new File(mc.mcDataDir, "leaksclient.properties");
        if (file.exists()) try (InputStream in = new FileInputStream(file)) { cfg.load(in); }
        catch (IOException ex) { ex.printStackTrace(); }
        ClientRegistry.registerKeyBinding(menuKey);
        ClientRegistry.registerKeyBinding(lookKey);
        MinecraftForge.EVENT_BUS.register(this);
        ClientCommandHandler.instance.registerCommand(new CommandBase() {
            public String getCommandName() { return "leaks"; }
            public String getCommandUsage(ICommandSender s) { return "/leaks"; }
            public int getRequiredPermissionLevel() { return 0; }
            public void processCommand(ICommandSender s, String[] a) { openMenu = true; }
        });
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (openMenu || menuKey.isPressed()) { openMenu = false; mc.displayGuiScreen(new Menu()); }
        int sprint = mc.gameSettings.keyBindSprint.getKeyCode();
        if (on(3)) { KeyBinding.setKeyBindState(sprint, true); sprinting = true; }
        else if (sprinting) { KeyBinding.setKeyBindState(sprint, false); sprinting = false; }
        if (on(7)) {
            if (!bright) { oldGamma = mc.gameSettings.gammaSetting; bright = true; }
            mc.gameSettings.gammaSetting = 100F;
        } else if (bright) { mc.gameSettings.gammaSetting = oldGamma; bright = false; }
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent e) {
        if (mc.thePlayer == null || mc.theWorld == null) { looking = false; return; }
        if (e.phase == TickEvent.Phase.START) {
            int t = num("time", 0);
            if (t > 0) mc.theWorld.setWorldTime(t == 1 ? 6000 : t == 2 ? 12500 : 18000);
            if (on(6)) mc.thePlayer.hurtTime = 0;
            boolean want = on(4) && mc.currentScreen == null && lookKey.isKeyDown();
            if (want && !looking) {
                camYaw = mc.thePlayer.rotationYaw; camPitch = mc.thePlayer.rotationPitch;
                oldView = mc.gameSettings.thirdPersonView;
                mc.gameSettings.thirdPersonView = 1;
            } else if (!want && looking) mc.gameSettings.thirdPersonView = oldView;
            looking = want;
            if (looking) {
                yaw = mc.thePlayer.rotationYaw; pitch = mc.thePlayer.rotationPitch;
                prevYaw = mc.thePlayer.prevRotationYaw; prevPitch = mc.thePlayer.prevRotationPitch;
                mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = camYaw;
                mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = camPitch;
            }
        } else if (looking) {
            camYaw = mc.thePlayer.rotationYaw; camPitch = mc.thePlayer.rotationPitch;
            mc.thePlayer.rotationYaw = yaw; mc.thePlayer.rotationPitch = pitch;
            mc.thePlayer.prevRotationYaw = prevYaw; mc.thePlayer.prevRotationPitch = prevPitch;
        }
    }

    @SubscribeEvent
    public void click(MouseEvent e) {
        if (e.buttonstate && e.button == 0) left.add(System.currentTimeMillis());
        if (e.buttonstate && e.button == 1) right.add(System.currentTimeMillis());
    }

    static int cps(List<Long> list) {
        long limit = System.currentTimeMillis() - 1000;
        while (!list.isEmpty() && list.get(0) < limit) list.remove(0);
        return list.size();
    }

    String text(int i) {
        if (i == 0) return "FPS: " + Minecraft.getDebugFPS();
        if (i == 1) return "CPS: " + cps(left) + " | " + cps(right);
        if (i == 2) {
            NetworkPlayerInfo p = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            return "Ping: " + (p == null ? 0 : p.getResponseTime()) + " ms";
        }
        return "Sprint: ligado";
    }

    void drawHud() {
        for (int i = 0; i < 4; i++) {
            if (!on(i)) continue;
            int x = num("x" + i, 4), y = num("y" + i, 4 + i * 14);
            String s = text(i);
            Gui.drawRect(x - 2, y - 2, x + mc.fontRendererObj.getStringWidth(s) + 2, y + 10, 0x80000000);
            mc.fontRendererObj.drawStringWithShadow(s, x, y, -1);
        }
    }

    @SubscribeEvent
    public void overlay(RenderGameOverlayEvent.Text e) {
        if (!(mc.currentScreen instanceof Editor)) drawHud();
        drawScoreboard(e.resolution);
    }

    @SubscribeEvent
    public void beforeOverlay(RenderGameOverlayEvent.Pre e) {
        if (e.type == RenderGameOverlayEvent.ElementType.ALL) GuiIngameForge.renderObjective = false;
    }

    void drawScoreboard(ScaledResolution res) {
        Scoreboard board = mc.theWorld.getScoreboard();
        ScorePlayerTeam mine = board.getPlayersTeam(mc.thePlayer.getName());
        ScoreObjective obj = null;
        if (mine != null && mine.getChatFormat().getColorIndex() >= 0)
            obj = board.getObjectiveInDisplaySlot(3 + mine.getChatFormat().getColorIndex());
        if (obj == null) obj = board.getObjectiveInDisplaySlot(1);
        if (obj == null) return;
        List<Score> scores = new ArrayList<Score>();
        for (Score s : board.getSortedScores(obj))
            if (s.getPlayerName() != null && !s.getPlayerName().startsWith("#")) scores.add(s);
        if (scores.size() > 15) scores = scores.subList(scores.size() - 15, scores.size());
        FontRenderer f = mc.fontRendererObj;
        List<String> names = new ArrayList<String>();
        int w = f.getStringWidth(obj.getDisplayName());
        for (Score s : scores) {
            String n = ScorePlayerTeam.formatPlayerName(board.getPlayersTeam(s.getPlayerName()), s.getPlayerName());
            names.add(n);
            w = Math.max(w, f.getStringWidth(n + ": " + s.getScorePoints()));
        }
        float scale = num("score", 100) / 100F;
        GlStateManager.pushMatrix();
        GlStateManager.translate(res.getScaledWidth(), res.getScaledHeight() / 2F, 0);
        GlStateManager.scale(scale, scale, 1);
        int x = -w - 4, y = (scores.size() + 1) * 9 / 2;
        for (int i = 0; i < scores.size(); i++) {
            y -= 9;
            Gui.drawRect(x - 2, y, -1, y + 9, 0x50000000);
            f.drawString(names.get(i), x, y, -1);
            String p = "" + scores.get(i).getScorePoints();
            f.drawString(p, -2 - f.getStringWidth(p), y, 0xFF5555);
        }
        Gui.drawRect(x - 2, y - 10, -1, y, 0x70000000);
        f.drawString(obj.getDisplayName(), x + (w - f.getStringWidth(obj.getDisplayName())) / 2, y - 9, -1);
        GlStateManager.popMatrix();
    }

    @SubscribeEvent
    public void chat(RenderGameOverlayEvent.Chat e) {
        if (!on(8)) return;
        e.setCanceled(true);
        GuiNewChat chat = mc.ingameGUI.getChatGUI();
        List<ChatLine> lines = ReflectionHelper.getPrivateValue(GuiNewChat.class, chat, "field_146253_i", "drawnChatLines");
        int scroll = ReflectionHelper.<Integer, GuiNewChat>getPrivateValue(GuiNewChat.class, chat, "field_146250_j", "scrollPos");
        GlStateManager.pushMatrix();
        GlStateManager.translate(e.posX + 2, e.posY + 20, 0);
        GlStateManager.scale(chat.getChatScale(), chat.getChatScale(), 1);
        for (int i = 0; i < chat.getLineCount() && i + scroll < lines.size(); i++) {
            ChatLine line = lines.get(i + scroll);
            int age = mc.ingameGUI.getUpdateCounter() - line.getUpdatedCounter();
            if (age >= 200 && !chat.getChatOpen()) continue;
            float fade = chat.getChatOpen() || age < 180 ? 1F : (200 - age) / 20F;
            int alpha = (int) (255 * fade * (mc.gameSettings.chatOpacity * 0.9F + 0.1F));
            if (alpha <= 3) continue;
            GlStateManager.enableBlend();
            mc.fontRendererObj.drawStringWithShadow(line.getChatComponent().getFormattedText(), 0, -i * 9 - 8, 0xFFFFFF | alpha << 24);
        }
        GlStateManager.popMatrix();
    }

    @SubscribeEvent
    public void blockOverlay(DrawBlockHighlightEvent e) {
        if (e.target == null || e.target.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return;
        BlockPos pos = e.target.getBlockPos();
        net.minecraft.block.Block block = mc.theWorld.getBlockState(pos).getBlock();
        if (block.getMaterial() == net.minecraft.block.material.Material.air) return;
        e.setCanceled(true);
        block.setBlockBoundsBasedOnState(mc.theWorld, pos);
        Entity p = e.player;
        double x = p.lastTickPosX + (p.posX - p.lastTickPosX) * e.partialTicks;
        double y = p.lastTickPosY + (p.posY - p.lastTickPosY) * e.partialTicks;
        double z = p.lastTickPosZ + (p.posZ - p.lastTickPosZ) * e.partialTicks;
        int c = RGB[num("color", 0) % RGB.length];
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        GL11.glLineWidth(2F);
        GlStateManager.color((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 0.9F);
        RenderGlobal.drawSelectionBoundingBox(block.getSelectedBoundingBox(mc.theWorld, pos)
                .expand(0.002, 0.002, 0.002).offset(-x, -y, -z));
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    @SubscribeEvent
    public void tnt(RenderWorldLastEvent e) {
        if (!on(5)) return;
        RenderManager rm = mc.getRenderManager();
        for (Entity en : mc.theWorld.loadedEntityList) {
            if (!(en instanceof EntityTNTPrimed)) continue;
            float time = Math.max(0, (((EntityTNTPrimed) en).fuse - e.partialTicks) / 20F);
            String s = String.format("%.1fs", time);
            GlStateManager.pushMatrix();
            GlStateManager.translate(
                    en.lastTickPosX + (en.posX - en.lastTickPosX) * e.partialTicks - rm.viewerPosX,
                    en.lastTickPosY + (en.posY - en.lastTickPosY) * e.partialTicks - rm.viewerPosY + 1.5,
                    en.lastTickPosZ + (en.posZ - en.lastTickPosZ) * e.partialTicks - rm.viewerPosZ);
            GlStateManager.rotate(-rm.playerViewY, 0, 1, 0);
            GlStateManager.rotate(rm.playerViewX * (mc.gameSettings.thirdPersonView == 2 ? -1 : 1), 1, 0, 0);
            GlStateManager.scale(-0.027F, -0.027F, 0.027F);
            GlStateManager.disableLighting();
            GlStateManager.disableDepth();
            mc.fontRendererObj.drawString(s, -mc.fontRendererObj.getStringWidth(s) / 2, 0,
                    time > 2 ? 0x55FF55 : 0xFF5555);
            GlStateManager.enableDepth();
            GlStateManager.enableLighting();
            GlStateManager.color(1, 1, 1, 1);
            GlStateManager.popMatrix();
        }
    }

    class Menu extends GuiScreen {
        public void initGui() {
            buttonList.clear();
            for (int i = 0; i < 15; i++) {
                String label;
                if (i < 9) label = MODS[i] + ": " + (on(i) ? "§aON" : "§cOFF");
                else if (i == 9) label = "Hora: " + TIMES[num("time", 0)];
                else if (i == 10) label = "Bloco: " + COLORS[num("color", 0)];
                else if (i == 11) label = "Score - (" + num("score", 100) + "%)";
                else if (i == 12) label = "Score + (" + num("score", 100) + "%)";
                else label = i == 13 ? "Editar HUD" : "Fechar";
                buttonList.add(new GuiButton(i, width / 2 - 154 + i % 2 * 158, 28 + i / 2 * 22, 150, 20, label));
            }
        }
        protected void actionPerformed(GuiButton b) {
            int i = b.id;
            if (i < 9) set("mod" + i, on(i) ? 0 : 1);
            else if (i == 9) set("time", (num("time", 0) + 1) % TIMES.length);
            else if (i == 10) set("color", (num("color", 0) + 1) % COLORS.length);
            else if (i < 13) set("score", Math.max(50, Math.min(200, num("score", 100) + (i == 11 ? -10 : 10))));
            else { mc.displayGuiScreen(i == 13 ? new Editor() : null); save(); return; }
            save();
            initGui();
        }
        public void drawScreen(int mx, int my, float pt) {
            drawDefaultBackground();
            drawCenteredString(fontRendererObj, "§lLEAKS CLIENT §b1.0.2", width / 2, 10, -1);
            super.drawScreen(mx, my, pt);
        }
        public boolean doesGuiPauseGame() { return false; }
    }

    class Editor extends GuiScreen {
        int held = -1, dx, dy;
        public void drawScreen(int mx, int my, float pt) {
            drawCenteredString(fontRendererObj, "Arraste os itens do HUD", width / 2, height / 2, -1);
            drawHud();
        }
        protected void mouseClicked(int mx, int my, int button) {
            for (int i = 0; i < 4; i++) {
                int x = num("x" + i, 4), y = num("y" + i, 4 + i * 14);
                if (on(i) && mx >= x - 2 && mx <= x + fontRendererObj.getStringWidth(text(i)) + 2
                        && my >= y - 2 && my <= y + 10) { held = i; dx = mx - x; dy = my - y; }
            }
        }
        protected void mouseClickMove(int mx, int my, int button, long time) {
            if (held < 0) return;
            set("x" + held, Math.max(2, Math.min(width - 20, mx - dx)));
            set("y" + held, Math.max(2, Math.min(height - 10, my - dy)));
        }
        protected void mouseReleased(int mx, int my, int button) { held = -1; }
        public void onGuiClosed() { save(); }
        public boolean doesGuiPauseGame() { return false; }
    }
}
