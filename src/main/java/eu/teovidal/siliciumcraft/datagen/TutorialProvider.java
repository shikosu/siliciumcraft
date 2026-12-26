package eu.teovidal.siliciumcraft.datagen;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import com.google.common.hash.Hashing;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.client.tutorial.Tutorial;
import eu.teovidal.siliciumcraft.client.tutorial.Tutorials;
import net.minecraft.Util;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;

/** Écrit le décor de chaque tutoriel, au format des structures, là où Ponder le cherche. */
final class TutorialProvider implements DataProvider {

    private final PackOutput.PathProvider paths;

    TutorialProvider(PackOutput output) {
        this.paths = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "ponder");
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        return CompletableFuture.runAsync(() -> Tutorials.all().forEach(tutorial -> write(cache, tutorial)),
                Util.backgroundExecutor());
    }

    private void write(CachedOutput cache, Tutorial tutorial) {
        Path path = paths.file(ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, tutorial.id()), "nbt");
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.writeCompressed(tutorial.stage().toNbt(), bytes);
            byte[] content = bytes.toByteArray();
            // writeIfNeeded ne touche au fichier que si son empreinte a changé.
            cache.writeIfNeeded(path, content, Hashing.sha256().hashBytes(content));
        } catch (IOException exception) {
            throw new UncheckedIOException("Décor de tutoriel non écrit : " + path, exception);
        }
    }

    @Override
    public String getName() {
        return "Décors des tutoriels";
    }
}
