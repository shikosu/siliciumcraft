package eu.teovidal.siliciumcraft.energy;

import net.neoforged.neoforge.energy.EnergyStorage;

/**
 * Tampon d'énergie FE d'un convertisseur. {@link EnergyStorage} est l'implémentation
 * standard de NeoForge ; on y ajoute deux choses : prévenir la BlockEntity à chaque
 * changement (pour la sauvegarde), et laisser le convertisseur lui-même remplir ou vider
 * le tampon alors que ce sens est interdit aux autres mods.
 */
public final class FeBuffer extends EnergyStorage {

    /** Équivalence du pont FE : 1 FE = 1 J (décision D24). */
    public static final double JOULES_PER_FE = 1.0;

    /** Rendement de chaque conversion, dans un sens comme dans l'autre (décision D24). */
    public static final double EFFICIENCY = 0.95;

    private final Runnable onChanged;

    /**
     * @param capacityFe   capacité en FE
     * @param maxReceiveFe entrée maximale par appel pour les autres mods (0 = interdite)
     * @param maxExtractFe sortie maximale par appel pour les autres mods (0 = interdite)
     * @param onChanged    appelé après chaque modification
     */
    public FeBuffer(int capacityFe, int maxReceiveFe, int maxExtractFe, Runnable onChanged) {
        super(capacityFe, maxReceiveFe, maxExtractFe);
        this.onChanged = onChanged;
    }

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        int received = super.receiveEnergy(toReceive, simulate);
        if (received > 0 && !simulate) {
            onChanged.run();
        }
        return received;
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        int extracted = super.extractEnergy(toExtract, simulate);
        if (extracted > 0 && !simulate) {
            onChanged.run();
        }
        return extracted;
    }

    /** Remplissage par le convertisseur ; ce qui dépasse la capacité est perdu. */
    public void produce(int fe) {
        setStored(energy + fe);
    }

    /**
     * Prélèvement par le convertisseur.
     *
     * @return quantité réellement prélevée, limitée par le contenu
     */
    public int consume(int fe) {
        int consumed = Math.min(energy, fe);
        setStored(energy - consumed);
        return consumed;
    }

    /** Fixe le contenu, borné entre 0 et la capacité (aussi utilisé à la lecture d'une sauvegarde). */
    public void setStored(int fe) {
        int bounded = Math.clamp(fe, 0, capacity);
        if (bounded != energy) {
            energy = bounded;
            onChanged.run();
        }
    }
}
