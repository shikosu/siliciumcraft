package eu.teovidal.siliciumcraft.gametest;

import java.util.EnumSet;
import java.util.Set;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineBlock;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlock;
import eu.teovidal.siliciumcraft.registry.ModSounds;
import eu.teovidal.siliciumcraft.sound.MachineSound;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Ce que l'on peut vérifier des sons sans oreilles : quelle machine fait quel bruit, et avec quel fichier. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class SoundGameTests {

    private SoundGameTests() {
        // Classe utilitaire : pas d'instance.
    }

    /** Une machine s'entend quand elle travaille, et seulement là ; aucun son du mod n'est oublié. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void aMachineIsHeardOnlyWhenItWorks(GameTestHelper helper) {
        Set<MachineSound> used = EnumSet.noneOf(MachineSound.class);
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState off = block.defaultBlockState();
            helper.assertTrue(MachineSound.of(off).isEmpty(), block + " fait du bruit à l'arrêt");
            BlockState on = block instanceof ConveyorBlock ? off.setValue(ConveyorBlock.RUNNING, true)
                    : off.trySetValue(BlockStateProperties.LIT, true);
            boolean machine = block instanceof MachineBlock || block instanceof AssemblyMachineBlock;
            helper.assertTrue(!machine || MachineSound.of(on).isPresent(), block + " travaille en silence");
            MachineSound.of(on).ifPresent(used::add);
        }
        helper.assertTrue(used.equals(EnumSet.allOf(MachineSound.class)), "sons que rien ne joue, hors de " + used);
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void everySoundHasItsFile(GameTestHelper helper) {
        for (MachineSound sound : MachineSound.values()) {
            helper.assertTrue(BuiltInRegistries.SOUND_EVENT.containsValue(ModSounds.event(sound)),
                    sound.id() + " n'est pas enregistré");
            String path = "/assets/" + SiliciumCraft.MODID + "/sounds/" + sound.file() + ".ogg";
            helper.assertTrue(SiliciumCraft.class.getResource(path) != null, "fichier absent : " + path);
        }
        helper.succeed();
    }
}
