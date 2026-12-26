package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.teovidal.siliciumcraft.block.GridMachineBlock;
import eu.teovidal.siliciumcraft.block.SignalConnectable;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Machine de la ligne de montage, de une à trois cases posées d'un coup, comme un lit. Les panneaux la
 * traversent de gauche à droite, vu de face.
 *
 * <p>Tout est dans la première case ({@code PART = 0}) : la BlockEntity, la prise de courant au dos et le
 * connecteur de signal sur le dessus. Les autres cases lui renvoient les clics et les objets.
 */
public class AssemblyMachineBlock extends GridMachineBlock
        implements SignalConnectable, NetworkConnectable, IndustrialPart {

    public static final MapCodec<AssemblyMachineBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance
            .group(AssemblyKind.CODEC.fieldOf("kind").forGetter(AssemblyMachineBlock::kind), propertiesCodec())
            .apply(instance, AssemblyMachineBlock::new));

    /** Allumée : elle travaille ; pour le four, il est chaud. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /**
     * Rang de la case, depuis l'entrée. Commun à toutes les machines, même d'une case : le jeu demande les
     * propriétés d'un bloc avant que son constructeur ait reçu son type.
     */
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, AssemblyKind.MAX_CELLS - 1);

    private final AssemblyKind kind;

    public AssemblyMachineBlock(AssemblyKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(LIT, false).setValue(PART, 0));
    }

    public AssemblyKind kind() {
        return kind;
    }

    @Override
    protected MapCodec<AssemblyMachineBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT, PART);
    }

    // ---- Cases -----------------------------------------------------------------------------------

    /** @return le sens de passage des panneaux : vers la droite, vu de face */
    public static Direction flow(BlockState state) {
        return state.getValue(FACING).getCounterClockWise();
    }

    /** @return la position de la première case d'une machine, d'après n'importe laquelle */
    public static BlockPos mainPos(BlockPos pos, BlockState state) {
        return pos.relative(flow(state), -state.getValue(PART));
    }

    @Nullable
    private static AssemblyMachineBlockEntity machineAt(Level level, BlockPos pos, BlockState state) {
        BlockPos main = mainPos(pos, state);
        return level.isLoaded(main) && level.getBlockEntity(main) instanceof AssemblyMachineBlockEntity machine
                ? machine : null;
    }

    /**
     * Inventaire vu d'une case. Le dessous est pris par le réseau, et le bout de la ligne ne rend que les
     * panneaux finis : une bobine vide n'a rien à y faire.
     */
    @Nullable
    public static IItemHandler itemsAt(Level level, BlockPos pos, BlockState state, @Nullable Direction side) {
        AssemblyMachineBlockEntity machine = machineAt(level, pos, state);
        if (machine == null || side == Direction.DOWN) {
            return null;
        }
        return side == flow(state) ? machine.lineExit() : machine.automation();
    }

    private boolean isLast(BlockState state) {
        return state.getValue(PART) == kind.cells() - 1;
    }

    /** Refuse la pose s'il n'y a pas la place pour toutes les cases. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        for (int part = 1; part < kind.cells(); part++) {
            BlockPos cell = context.getClickedPos().relative(flow(state), part);
            if (!context.getLevel().getBlockState(cell).canBeReplaced(context)
                    || !context.getLevel().getWorldBorder().isWithinBounds(cell)) {
                return null;
            }
        }
        return state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
                            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) {
            for (int part = 1; part < kind.cells(); part++) {
                level.setBlock(pos.relative(flow(state), part), state.setValue(PART, part), Block.UPDATE_ALL);
            }
        }
    }

    /** Une case disparaît avec sa voisine : casser n'importe laquelle retire toute la machine. */
    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level,
                                     BlockPos pos, BlockPos neighbourPos) {
        int part = state.getValue(PART);
        boolean broken = side == flow(state) && !isLast(state) && !isCell(neighbour, state, part + 1)
                || side == flow(state).getOpposite() && part > 0 && !isCell(neighbour, state, part - 1);
        return broken ? Blocks.AIR.defaultBlockState() : state;
    }

    private boolean isCell(BlockState neighbour, BlockState state, int part) {
        return neighbour.is(this) && neighbour.getValue(FACING) == state.getValue(FACING)
                && neighbour.getValue(PART) == part;
    }

    /**
     * Le butin vient de la première case. En créatif, ou sans le bon outil, on la retire d'avance et sans
     * butin : sinon, casser une autre case la ferait tomber, comme pour une porte en fer.
     */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && state.getValue(PART) > 0
                && (player.isCreative() || !player.hasCorrectToolForDrops(state, level, pos))) {
            BlockPos main = mainPos(pos, state);
            if (level.getBlockState(main).is(this)) {
                level.setBlock(main, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    // ---- Raccordements ----------------------------------------------------------------------------

    /** @return {@code null} pour les cases sans prise */
    @Nullable
    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(PART) == 0 ? state.getValue(FACING).getOpposite() : null;
    }

    @Override
    public boolean connectsToSignals(BlockState state, Direction side) {
        return side == Direction.UP && state.getValue(PART) == 0;
    }

    @Override
    public boolean connectsToNetwork(BlockState state, Direction side) {
        return side == Direction.DOWN;
    }

    // ---- Fonctionnement -----------------------------------------------------------------------------

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (player instanceof ServerPlayer serverPlayer) {
            AssemblyMachineBlockEntity machine = machineAt(level, pos, state);
            if (machine != null) {
                serverPlayer.openMenu(machine);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        level.invalidateCapabilities(pos); // les cases sans BlockEntity n'ont personne pour le faire
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof AssemblyMachineBlockEntity machine) {
                machine.dropContents();
            }
            level.invalidateCapabilities(pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == 0 ? AssemblyMachineBlockEntity.create(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.ASSEMBLY_MACHINE.get(), level.isClientSide
                ? (tickLevel, pos, tickState, machine) -> machine.clientTick()
                : (tickLevel, pos, tickState, machine) -> machine.serverTick());
    }
}
