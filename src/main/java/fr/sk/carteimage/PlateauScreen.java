package fr.sk.carteimage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Vue « plateau » d'un tonneau : mêmes cases, mêmes clics qu'en vanilla, autre affichage. */
public class PlateauScreen extends Screen {
    static final int TOUCHE = 296; // F7
    static boolean actif;

    private static final int LARGEUR = 420, HAUTEUR = 300;
    private record Case(int slot, int x, int y, int l, int h, int couleur, boolean compteur) {
        boolean contient(double px, double py) { return px >= x && px < x + l && py >= y && py < y + h; }
    }

    private final ChestMenu menu;
    private final Component titre;
    private final List<Case> cases = new ArrayList<>();

    private PlateauScreen(ChestMenu menu, Component titre) {
        super(titre);
        this.menu = menu;
        this.titre = titre;
        int bleu = 0xFF2AA8E0, jaune = 0xFFE8D820, vert = 0xFF9CCC28, orange = 0xFFF08020;
        int violet = 0xFFA048A8, noir = 0xFF101010, mort = 0xFF707070, main = 0xFFD03030;
        // Joueur du haut
        ajouter(3, 126, 20, 40, 40, violet, true);
        ajouter(4, 186, 6, 48, 68, bleu, false);
        ajouter(5, 254, 20, 40, 40, noir, false);
        // Lieux et case centrale
        ajouter(12, 120, 80, 48, 68, vert, false);
        ajouter(13, 195, 99, 30, 30, 0xFF505050, false);
        ajouter(14, 252, 80, 48, 68, orange, false);
        // Joueur du bas
        ajouter(21, 126, 168, 40, 40, noir, false);
        ajouter(22, 186, 154, 48, 68, jaune, false);
        ajouter(23, 254, 168, 40, 40, violet, true);
        // Cartes mortes : à gauche pour le haut, à droite pour le bas
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                ajouter(r * 9 + c, 318 + c * 33, 70 + r * 45, 30, 42, mort, false);
                ajouter(r * 9 + 6 + c, 6 + c * 33, 70 + r * 45, 30, 42, mort, false);
            }
        }
        // Main : première rangée de l'inventaire
        for (int i = 0; i < 9; i++) ajouter(27 + i, 14 + i * 44, 236, 40, 56, main, false);
        // Reste de l'inventaire, en petit en haut à droite
        for (int i = 0; i < 27; i++) ajouter(36 + i, 312 + (i % 9) * 11, 6 + (i / 9) * 11, 11, 11, 0xFF404040, false);
    }

    private void ajouter(int slot, int x, int y, int l, int h, int couleur, boolean compteur) {
        cases.add(new Case(slot, x, y, l, h, couleur, compteur));
    }

    /** Remplace l'écran du tonneau par le plateau quand le mode est activé. */
    static void tick(Minecraft mc) {
        if (actif && mc.screen instanceof ContainerScreen ecran && ecran.getMenu().getRowCount() == 3) {
            Cartes.rechargerSiModifie();
            mc.setScreen(new PlateauScreen(ecran.getMenu(), ecran.getTitle()));
        } else if (mc.screen instanceof PlateauScreen p && mc.player != null && mc.player.containerMenu != p.menu) {
            mc.setScreen(null);
        }
    }

    private float echelle() { return Math.min(width / (float) LARGEUR, height / (float) HAUTEUR); }
    private double versX(double x) { return (x - (width - LARGEUR * echelle()) / 2) / echelle(); }
    private double versY(double y) { return (y - (height - HAUTEUR * echelle()) / 2) / echelle(); }

    private Case sous(double x, double y) {
        for (Case c : cases) if (c.contient(versX(x), versY(y))) return c;
        return null;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        float s = echelle();
        g.fill(0, 0, width, height, 0xC0000000);
        g.pose().pushMatrix();
        g.pose().translate((width - LARGEUR * s) / 2, (height - HAUTEUR * s) / 2);
        g.pose().scale(s, s);
        Cartes.Image fond = Cartes.plateau();
        if (fond != null) {
            Cartes.dessiner(g, fond, 0, 0, LARGEUR, HAUTEUR);
        } else {
            g.fill(0, 0, LARGEUR, 230, 0xFF1F4D36);
            g.fill(0, 230, LARGEUR, HAUTEUR, 0xFF5A3A22);
            g.fill(108, 114, 192, 115, 0x60FFFFFF);
            g.fill(228, 114, 312, 115, 0x60FFFFFF);
            g.text(font, "F7 : vue normale", 6, 6, 0xFFFFFFFF);
            g.text(font, "Morts", 6, 58, 0xFFCCCCCC);
            g.text(font, "Morts", 318, 58, 0xFFCCCCCC);
        }
        Case survol = sous(mouseX, mouseY);
        for (Case c : cases) {
            if (fond == null) {
                g.fill(c.x - 1, c.y - 1, c.x + c.l + 1, c.y + c.h + 1, c.couleur);
                g.fill(c.x, c.y, c.x + c.l, c.y + c.h, 0xFF2B2B2B);
            }
            if (c == survol) g.fill(c.x, c.y, c.x + c.l, c.y + c.h, 0x50FFFFFF);
            ItemStack stack = menu.getSlot(c.slot).getItem();
            if (!stack.isEmpty()) objet(g, stack, c.x, c.y, c.l, c.h, !c.compteur);
            if (c.compteur) {
                g.centeredText(font, "Points : " + stack.getCount(), c.x + c.l / 2, c.y + c.h + 3, 0xFFFFFF55);
            }
        }
        ItemStack tenu = menu.getCarried();
        if (!tenu.isEmpty()) {
            g.nextStratum();
            objet(g, tenu, (int) versX(mouseX) - 15, (int) versY(mouseY) - 21, 30, 42, true);
        }
        g.pose().popMatrix();

        if (survol == null || !tenu.isEmpty()) return;
        ItemStack stack = menu.getSlot(survol.slot).getItem();
        if (stack.isEmpty()) return;
        Cartes.Image image = Cartes.trouver(stack);
        if (image != null) {
            // Grand aperçu du côté opposé à la souris
            float e = Math.min(width * 0.25f / image.largeur(), height * 0.7f / image.hauteur());
            int l = Math.round(image.largeur() * e), h = Math.round(image.hauteur() * e);
            g.nextStratum();
            Cartes.dessiner(g, image, mouseX < width / 2 ? width - l - 6 : 6, (height - h) / 2, l, h);
        }
        g.setTooltipForNextFrame(font, stack, mouseX, mouseY);
    }

    /** Image de la carte si elle existe, sinon l'objet Minecraft agrandi avec sa quantité. */
    private void objet(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int l, int h, boolean avecImage) {
        Cartes.Image image = avecImage ? Cartes.trouver(stack) : null;
        if (image != null) {
            float e = Math.min(l / (float) image.largeur(), h / (float) image.hauteur());
            int il = Math.round(image.largeur() * e), ih = Math.round(image.hauteur() * e);
            Cartes.dessiner(g, image, x + (l - il) / 2, y + (h - ih) / 2, il, ih);
            return;
        }
        int taille = Math.min(l, h);
        g.pose().pushMatrix();
        g.pose().translate(x + (l - taille) / 2f, y + (h - taille) / 2f);
        g.pose().scale(taille / 16f, taille / 16f);
        g.item(stack, 0, 0);
        g.itemDecorations(font, stack, 0, 0);
        g.pose().popMatrix();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Case c = sous(event.x(), event.y());
        // Un clic hors d'une case ne fait rien : impossible de jeter une carte par erreur
        if (c != null && event.button() <= 1) {
            minecraft.gameMode.handleContainerInput(menu.containerId, c.slot, event.button(),
                    event.hasShiftDown() ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP, minecraft.player);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == TOUCHE) {
            actif = false;
            minecraft.setScreen(new ContainerScreen(menu, minecraft.player.getInventory(), titre));
            return true;
        }
        if (minecraft.options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        minecraft.player.closeContainer();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
