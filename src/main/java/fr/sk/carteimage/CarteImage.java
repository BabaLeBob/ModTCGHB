package fr.sk.carteimage;

import fr.sk.carteimage.mixin.HoveredSlotAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

public class CarteImage implements ClientModInitializer {
    private static final int TOUCHE_COPIER = 297; // F8
    private String message = "";
    private long finMessage;

    @Override
    public void onInitializeClient() {
        Cartes.charger();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(PlateauScreen::tick);
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?>)) return;
            Cartes.rechargerSiModifie();
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> dessiner(graphics, s, mouseX));
            ScreenKeyboardEvents.afterKeyPress(screen).register((s, event) -> {
                if (event.key() == TOUCHE_COPIER) copier(s);
                if (event.key() == PlateauScreen.TOUCHE) PlateauScreen.actif = true;
            });
        });
    }

    /** Lignes de description de l'objet survolé, ou null. */
    private static List<String> lore(Object screen) {
        Slot slot = ((HoveredSlotAccessor) screen).carteimage$getHoveredSlot();
        if (slot == null || !slot.hasItem()) return null;
        ItemStack stack = slot.getItem();
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return null;
        List<String> lignes = new ArrayList<>();
        for (Component c : lore.lines()) lignes.add(Cartes.nettoyer(c.getString()));
        return lignes;
    }

    private void dessiner(GuiGraphicsExtractor graphics, Object screen, int mouseX) {
        if (System.currentTimeMillis() < finMessage) {
            graphics.text(Minecraft.getInstance().font, message, 4, 4, 0xFFFFFF55);
        }
        List<String> lignes = lore(screen);
        if (lignes == null) return;
        Cartes.Image image = Cartes.trouver(lignes);
        if (image == null) return;

        int ecranL = graphics.guiWidth();
        int ecranH = graphics.guiHeight();
        float echelle = Math.min(ecranL * 0.28f / image.largeur(), ecranH * 0.75f / image.hauteur());
        int l = Math.max(1, Math.round(image.largeur() * echelle));
        int h = Math.max(1, Math.round(image.hauteur() * echelle));
        // Du côté opposé à la souris, pour ne pas cacher l'infobulle
        int x = mouseX < ecranL / 2 ? ecranL - l - 6 : 6;
        int y = (ecranH - h) / 2;
        Cartes.dessiner(graphics, image, x, y, l, h);
    }

    /** F8 : copie le bloc à coller dans cartes.json pour la carte survolée. */
    private void copier(Object screen) {
        List<String> lignes = lore(screen);
        if (lignes == null) return;
        List<String> id = new ArrayList<>();
        // On remonte depuis l'avant-dernière ligne, jusqu'au séparateur (2 lignes au plus)
        for (int i = lignes.size() - 2; i >= 0 && id.size() < 2; i--) {
            if (!lignes.get(i).matches(".*[\\p{L}\\p{N}].*")) break;
            id.add(0, lignes.get(i));
        }
        if (id.isEmpty()) return;
        Minecraft.getInstance().keyboardHandler.setClipboard(Cartes.blocJson(id));
        message = "Carte copiée : colle-la dans cartes.json";
        finMessage = System.currentTimeMillis() + 2500;
    }
}
