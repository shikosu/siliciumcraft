package eu.teovidal.siliciumcraft.datagen;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.registry.ModSounds;
import eu.teovidal.siliciumcraft.sound.MachineSound;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.common.data.SoundDefinition;
import net.neoforged.neoforge.common.data.SoundDefinitionsProvider;

/** Écrit {@code sounds.json} : le fichier, la portée et le sous-titre de chaque son. Refuse un fichier absent. */
final class ModSoundProvider extends SoundDefinitionsProvider {

    ModSoundProvider(PackOutput output, ExistingFileHelper files) {
        super(output, SiliciumCraft.MODID, files);
    }

    /** @return clé du sous-titre, affiché aux joueurs qui l'ont demandé dans les options d'accessibilité */
    static String subtitle(MachineSound sound) {
        return "subtitles.siliciumcraft." + sound.id();
    }

    @Override
    public void registerSounds() {
        for (MachineSound sound : MachineSound.values()) {
            ResourceLocation file = ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, sound.file());
            add(ModSounds.event(sound), SoundDefinition.definition().subtitle(subtitle(sound))
                    .with(SoundDefinition.Sound.sound(file, SoundDefinition.SoundType.SOUND)
                            .attenuationDistance(sound.rangeBlocks())));
        }
    }
}
