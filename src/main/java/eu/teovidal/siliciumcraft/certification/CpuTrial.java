package eu.teovidal.siliciumcraft.certification;

import java.util.Optional;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationRun;
import eu.teovidal.siliciumcraft.sim.cpu.cert.Checkpoint;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/**
 * L'essai d'un plan de processeur, depuis le début : après un rechargement, il recommence. La graine du
 * programme aléatoire se déduit de celle du monde et de la puce : retirer puis remettre la puce ne change
 * pas de programme, et un échec se reproduit.
 */
public final class CpuTrial implements CertificationService.Trial {

    /** Chiffres hexadécimaux de l'empreinte mêlés à la graine : 64 bits. */
    private static final int SEED_DIGITS = 16;
    /** Constante de Fibonacci sur 64 bits : écarte les graines de deux tiers d'une même puce. */
    private static final long TIER_MIX = 0x9E37_79B9_7F4A_7C15L;

    private final LogicDesign design;
    private final Lithography tier;
    private final long seed;
    /** Où reprendre quand {@link #run} est à recréer. */
    private Checkpoint checkpoint = Checkpoint.START;
    /** Le circuit simulé ; {@code null} tant qu'il n'est pas en mémoire. */
    @Nullable
    private CertificationRun run;

    private CpuTrial(LogicDesign design, Lithography tier, long seed) {
        this.design = design;
        this.tier = tier;
        this.seed = seed;
    }

    /** À appeler sur le fil de calcul : l'empreinte d'un grand plan se calcule. */
    public static CpuTrial start(LogicDesign design, Lithography tier, long worldSeed) {
        long seed = worldSeed ^ chipBits(design) ^ TIER_MIX * (tier.ordinal() + 1);
        return new CpuTrial(design, tier, seed);
    }

    /** @return 64 bits de l'empreinte du plan ; 0 s'il n'en a pas, le banc dira alors pourquoi */
    private static long chipBits(LogicDesign design) {
        try {
            return Long.parseUnsignedLong(Fingerprint.silicon(design).substring(0, SEED_DIGITS), 16);
        } catch (IllegalArgumentException broken) { // sous-circuit absent ou récursif
            return 0;
        }
    }

    @Override
    public Optional<CertificationReport> advance(int work) {
        if (run == null) {
            run = new CertificationRun(design, tier, seed, checkpoint);
        }
        return run.advance(work);
    }

    @Override
    public int testsDone() {
        return (run == null ? checkpoint : run.checkpoint()).nextTest();
    }

    @Override
    public void release() {
        if (run != null) {
            checkpoint = run.checkpoint();
            run = null;
        }
    }
}
