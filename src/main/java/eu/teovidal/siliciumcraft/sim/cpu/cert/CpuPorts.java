package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/** Ports imposés au processeur du joueur (D58 et {@code docs/09-CPU-RV32I.md}). */
public final class CpuPorts {

    static final String CLK = "clk";
    static final String RESET = "reset";
    static final String IMEM_DATA = "imem_data";
    static final String DMEM_RDATA = "dmem_rdata";
    static final String IMEM_ADDR = "imem_addr";
    static final String DMEM_ADDR = "dmem_addr";
    static final String DMEM_WDATA = "dmem_wdata";
    static final String DMEM_WE = "dmem_we";
    static final String DMEM_BE = "dmem_be";
    static final String DEBUG_RETIRE = "debug_retire";
    static final String DEBUG_RD = "debug_rd";
    static final String DEBUG_DATA = "debug_data";
    static final String DEBUG_HALT = "debug_halt";

    static final int WORD_BITS = 32;
    static final int BYTE_LANES = 4;
    static final int REGISTER_BITS = 5;

    /** Entrées d'abord, puis sorties. */
    public static final List<BoardPort> REQUIRED = List.of(
            new BoardPort(CLK, 1, true),
            new BoardPort(RESET, 1, true),
            new BoardPort(IMEM_DATA, WORD_BITS, true),
            new BoardPort(DMEM_RDATA, WORD_BITS, true),
            new BoardPort(IMEM_ADDR, WORD_BITS, false),
            new BoardPort(DMEM_ADDR, WORD_BITS, false),
            new BoardPort(DMEM_WDATA, WORD_BITS, false),
            new BoardPort(DMEM_WE, 1, false),
            new BoardPort(DMEM_BE, BYTE_LANES, false),
            new BoardPort(DEBUG_RETIRE, 1, false),
            new BoardPort(DEBUG_RD, REGISTER_BITS, false),
            new BoardPort(DEBUG_DATA, WORD_BITS, false),
            new BoardPort(DEBUG_HALT, 1, false));

    private CpuPorts() {
    }

    /**
     * Compare les ports du plan à ceux imposés. Une horloge du plan, même à quartz, compte pour une entrée :
     * sur la puce, c'est une broche.
     *
     * @return le défaut {@code CPU_PORTS}, dont le détail liste les ports en cause : « nom » s'il manque ou
     *         s'il a la mauvaise largeur ou le mauvais sens, « +nom » s'il est en trop
     */
    public static Optional<ErcIssue> check(LogicDesign design) {
        Map<String, BoardPort> found = BoardPort.of(design.withSheet(design.sheet().withClocksAsInputs())).stream()
                .collect(Collectors.toMap(BoardPort::name, port -> port, (first, second) -> first));
        List<String> wrong = new ArrayList<>();
        for (BoardPort port : REQUIRED) {
            if (!port.equals(found.remove(port.name()))) {
                wrong.add(port.name());
            }
        }
        found.keySet().stream().sorted().forEach(name -> wrong.add("+" + name));
        return wrong.isEmpty() ? Optional.empty()
                : Optional.of(new ErcIssue(ErcIssue.Code.CPU_PORTS, new GridPoint(0, 0), String.join(", ", wrong)));
    }
}
