package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;
import java.util.Optional;

/**
 * Brochage en cours d'édition : le port choisi, ses déplacements et leur validité. Le brochage est
 * toujours complet et cohérent avec les ports : chaque port y a un emplacement qui convient.
 */
public final class PinoutEditor {

    private final List<BoardPort> ports;
    private Pinout pinout;
    private BoardPort selected;

    private PinoutEditor(List<BoardPort> ports, Pinout pinout) {
        this.ports = List.copyOf(ports);
        this.pinout = pinout;
    }

    /**
     * @param pinout brochage de départ, adapté aux ports par {@link Pinout#complete}
     * @return vide si les ports ne tiennent pas sur les faces d'une carte
     */
    public static Optional<PinoutEditor> of(Pinout pinout, List<BoardPort> ports) {
        return pinout.complete(ports).map(complete -> new PinoutEditor(ports, complete));
    }

    public List<BoardPort> ports() {
        return ports;
    }

    public Pinout pinout() {
        return pinout;
    }

    public PinSlot slot(BoardPort port) {
        return pinout.slots().get(port.name());
    }

    /** @return le port choisi */
    public Optional<BoardPort> selected() {
        return Optional.ofNullable(selected);
    }

    /** @param port un des {@link #ports()}, ou {@code null} pour ne rien choisir */
    public void select(BoardPort port) {
        selected = port;
    }

    /** @return le port de ce sens qui occupe ce conducteur */
    public Optional<BoardPort> portAt(BoardFace face, int rank, boolean input) {
        return ports.stream().filter(port -> {
            PinSlot slot = slot(port);
            return port.input() == input && slot.face() == face
                    && rank >= slot.firstRank() && rank < slot.firstRank() + port.width();
        }).findFirst();
    }

    /** @return {@code true} si une entrée et une sortie partagent ce conducteur */
    public boolean isBidirectional(BoardFace face, int rank) {
        return portAt(face, rank, true).isPresent() && portAt(face, rank, false).isPresent();
    }

    /**
     * @param firstRank rang demandé pour le bit 0 ; peut sortir de la face (refusé)
     * @return {@code true} si le port tient là sans chevaucher un autre port de même sens
     */
    public boolean canPlace(BoardPort port, BoardFace face, int firstRank) {
        if (firstRank < 0 || firstRank + port.width() > PinSlot.CONDUCTORS) {
            return false;
        }
        int mask = new PinSlot(face, firstRank).mask(port.width());
        return ports.stream()
                .filter(other -> other.input() == port.input() && !other.name().equals(port.name()))
                .allMatch(other -> slot(other).face() != face
                        || (slot(other).mask(other.width()) & mask) == 0);
    }

    /** @return {@code false}, sans rien changer, si l'emplacement est impossible */
    public boolean move(BoardPort port, BoardFace face, int firstRank) {
        if (!canPlace(port, face, firstRank)) {
            return false;
        }
        pinout = pinout.with(port.name(), new PinSlot(face, firstRank));
        return true;
    }

    /** Replace tous les ports automatiquement. */
    public void automatic() {
        // Ne peut pas échouer en pratique ; au pire le brochage courant, valide, est gardé.
        pinout = Pinout.EMPTY.complete(ports).orElse(pinout);
    }
}
