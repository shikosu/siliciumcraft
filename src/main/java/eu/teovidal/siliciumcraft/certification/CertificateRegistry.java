package eu.teovidal.siliciumcraft.certification;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.computer.CertificateLookup;
import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationRun;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuCertificate;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Processeurs certifiés du monde. Le certificat n'est jamais écrit sur l'item : toutes les puces d'un même
 * plan et d'une même gravure en profitent, et un joueur ne peut pas en fabriquer un.
 *
 * <p>Notion Minecraft, <b>SavedData</b> : des données du monde qui ne sont attachées à aucun bloc,
 * écrites dans {@code world/data/} avec la sauvegarde. Celui-ci vit dans le monde principal.
 */
public final class CertificateRegistry extends SavedData implements CertificateLookup {

    static final String FILE = SiliciumCraft.MODID + "_certificates";
    private static final String LIST_KEY = "certificates";
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<ChipKey, CpuCertificate> certificates = new LinkedHashMap<>();
    /** Augmente à chaque certificat nouveau : qui attendait une puce sait qu'il faut regarder à nouveau. */
    private int revision;

    CertificateRegistry() {
    }

    public static CertificateRegistry get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(CertificateRegistry::new, CertificateRegistry::load), FILE);
    }

    /** @return le certificat de cette puce, s'il vaut encore pour la suite de tests actuelle */
    public Optional<CpuCertificate> certificate(ChipKey chip) {
        return Optional.ofNullable(certificates.get(chip))
                .filter(found -> found.suiteVersion() == CertificationRun.SUITE_VERSION);
    }

    @Override
    public Optional<CpuSpec> find(ChipKey chip) {
        return certificate(chip).map(CpuCertificate::spec);
    }

    public void add(CpuCertificate certificate) {
        if (!certificate.equals(certificates.put(certificate.chip(), certificate))) {
            revision++;
            setDirty();
        }
    }

    public int revision() {
        return revision;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        certificates.values().forEach(certificate -> CertificationCodecs.CERTIFICATE
                .encodeStart(NbtOps.INSTANCE, certificate)
                .resultOrPartial(error -> LOGGER.error("Certificat non écrit : {}", error))
                .ifPresent(list::add));
        tag.put(LIST_KEY, list);
        return tag;
    }

    /** Une entrée illisible est ignorée : la puce sera à certifier de nouveau, le serveur continue. */
    static CertificateRegistry load(CompoundTag tag, HolderLookup.Provider registries) {
        CertificateRegistry registry = new CertificateRegistry();
        for (Tag entry : tag.getList(LIST_KEY, Tag.TAG_COMPOUND)) {
            CertificationCodecs.CERTIFICATE.parse(NbtOps.INSTANCE, entry)
                    .resultOrPartial(error -> LOGGER.warn("Certificat illisible, ignoré : {}", error))
                    .ifPresent(found -> registry.certificates.put(found.chip(), found));
        }
        return registry;
    }
}
