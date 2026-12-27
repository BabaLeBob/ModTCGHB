package fr.sk.carteimage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.regex.Pattern;

/** Lit config/carteimage/cartes.json et charge les images PNG du même dossier. */
final class Cartes {
    record Image(Identifier id, int largeur, int hauteur) {}
    private record Carte(String fichier, List<Pattern> lignes, int precision) {}

    private static final Logger LOG = LoggerFactory.getLogger("carteimage");
    private static final Path DOSSIER = FabricLoader.getInstance().getConfigDir().resolve("carteimage");
    private static final Path CONFIG = DOSSIER.resolve("cartes.json");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final List<Carte> CARTES = new ArrayList<>();
    private static final Map<String, Image> IMAGES = new HashMap<>();
    private static FileTime date, dateDossier;
    private static int compteur;

    static String nettoyer(String s) {
        return s.replaceAll("§.", "").replace('’', '\'').replace('\u00a0', ' ')
                .replaceAll("\\s+", " ").trim();
    }

    static String blocJson(List<String> lignes) {
        JsonObject o = new JsonObject();
        o.addProperty("image", "nom-de-ton-image.png");
        JsonArray a = new JsonArray();
        lignes.forEach(a::add);
        o.add("lignes", a);
        return GSON.toJson(o) + ",";
    }

    static void rechargerSiModifie() {
        try {
            if (!Files.exists(CONFIG) || !Files.getLastModifiedTime(CONFIG).equals(date)
                    || !Files.getLastModifiedTime(DOSSIER).equals(dateDossier)) charger();
        } catch (Exception e) {
            LOG.warn("Lecture impossible", e);
        }
    }

    static void charger() {
        try {
            Files.createDirectories(DOSSIER);
            if (!Files.exists(CONFIG)) {
                try (InputStream in = Cartes.class.getResourceAsStream("/cartes-exemple.json")) {
                    Files.copy(Objects.requireNonNull(in), CONFIG);
                }
            }
            date = Files.getLastModifiedTime(CONFIG);
            dateDossier = Files.getLastModifiedTime(DOSSIER);
            CARTES.clear();
            IMAGES.values().forEach(i -> {
                if (i != null) Minecraft.getInstance().getTextureManager().release(i.id());
            });
            IMAGES.clear();
            try (Reader r = Files.newBufferedReader(CONFIG, StandardCharsets.UTF_8)) {
                for (var element : GSON.fromJson(r, JsonArray.class)) {
                    JsonObject o = element.getAsJsonObject();
                    List<Pattern> lignes = new ArrayList<>();
                    int precision = 0;
                    for (var l : o.getAsJsonArray("lignes")) {
                        String texte = nettoyer(l.getAsString());
                        precision += texte.replace("*", "").length();
                        // * remplace n'importe quel texte (ex : un numéro qui change)
                        String regex = Pattern.quote(texte).replace("*", "\\E.*\\Q");
                        lignes.add(Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
                    }
                    if (!lignes.isEmpty()) CARTES.add(new Carte(o.get("image").getAsString(), lignes, precision));
                }
            }
            // La carte la plus précise est testée en premier
            CARTES.sort(Comparator.comparingInt(Carte::precision).reversed());
            LOG.info("{} cartes chargées", CARTES.size());
        } catch (Exception e) {
            LOG.error("Erreur dans cartes.json (virgule ou guillemet ?)", e);
        }
    }

    static Image trouver(net.minecraft.world.item.ItemStack stack) {
        var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore == null) return null;
        return trouver(lore.lines().stream().map(c -> nettoyer(c.getString())).toList());
    }

    static Image trouver(List<String> lore) {
        for (Carte c : CARTES) {
            if (c.lignes().stream().allMatch(p -> lore.stream().anyMatch(l -> p.matcher(l).matches()))) {
                if (!IMAGES.containsKey(c.fichier())) IMAGES.put(c.fichier(), lireImage(c.fichier()));
                return IMAGES.get(c.fichier());
            }
        }
        return null;
    }

    private static Image lireImage(String fichier) {
        try (InputStream in = Files.newInputStream(DOSSIER.resolve(fichier))) {
            NativeImage pixels = NativeImage.read(in);
            Identifier id = Identifier.fromNamespaceAndPath("carteimage", "carte_" + compteur++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, pixels));
            return new Image(id, pixels.getWidth(), pixels.getHeight());
        } catch (Exception e) {
            LOG.warn("Image introuvable ou pas en PNG : {}", fichier, e);
            return null;
        }
    }

    static void dessiner(GuiGraphicsExtractor graphics, Image image, int x, int y, int l, int h) {
        // Taille source = taille affichée : l'image entière est mise à l'échelle
        graphics.blit(RenderPipelines.GUI_TEXTURED, image.id(), x, y, 0, 0, l, h, l, h);
    }
}
