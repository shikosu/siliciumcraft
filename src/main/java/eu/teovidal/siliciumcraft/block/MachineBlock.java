package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Machine de fabrication : la prise réseau est à l'arrière, un clic droit ouvre l'écran. Toutes les
 * machines partagent cette classe ; {@link MachineKind} porte leurs différences.
 */
public class MachineBlock extends GridMachineBlock {

    /** Un Codec décrit comment écrire et relire un bloc : ici son type de machine et ses propriétés. */
    public static final MapCodec<MachineBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance
            .group(MachineKind.CODEC.fieldOf("kind").forGetter(MachineBlock::kind), propertiesCodec())
            .apply(instance, MachineBlock::new));

    /** Allumée : la machine travaille. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    /** Socle et coffret de la prise, en pixels, communs à toutes les machines. */
    private static final VoxelShape BASE = Shapes.or(Block.box(0, 0, 1, 16, 6, 16),
            Block.box(3, 6, 13, 13, 14, 16));

    /** Pupitre plus bas du graveur de ROM. */
    private static final VoxelShape DESK = Shapes.or(Block.box(0, 0, 1, 16, 5, 16),
            Block.box(3, 5, 13, 13, 13.5, 16));

    private final MachineKind kind;
    private final FacingShapes shapes;

    public MachineBlock(MachineKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        this.shapes = new FacingShapes(shape(kind));
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    /** Meuble commun et partie haute de chaque machine, en pixels : voir les modèles dans {@code art/}. */
    private static VoxelShape shape(MachineKind kind) {
        VoxelShape tool = switch (kind) {
            case LAMINATING_PRESS -> Shapes.or(Block.box(0, 6, 2, 16, 14, 12), Block.box(0, 14, 5.5, 16, 16, 10.5));
            case ETCHING_STATION -> Shapes.or(Block.box(1, 6, 2, 15, 11, 11),
                    Block.box(0.5, 11, 6.5, 15.5, 15.5, 12.5));
            case CNC_DRILL -> Shapes.or(Block.box(2, 6, 2, 14, 8, 12), Block.box(0, 6, 7.5, 16, 15, 11),
                    Block.box(5.5, 8, 3.5, 10.5, 15.5, 8));
            case SOLDERING_STATION -> Shapes.or(Block.box(0.5, 6, 1.5, 15.5, 6.5, 12.5),
                    Block.box(9, 6.5, 8, 15, 12.5, 13), Block.box(10, 6.5, 2, 14.5, 9.5, 5),
                    Block.box(1, 6.5, 3, 9, 13, 12));
            case DIFFUSION_FURNACE -> Shapes.or(Block.box(0, 6, 2, 9, 16, 12), Block.box(9, 6, 4, 16, 15, 10));
            case ARC_FURNACE -> Shapes.or(Block.box(2, 6, 1, 14, 11.5, 13),
                    Block.box(4.25, 11.5, 4.75, 11.75, 16, 10.25));
            case CRYSTAL_PULLER -> Shapes.or(Block.box(3, 6, 2, 13, 9, 12), Block.box(0.5, 6, 6, 2.5, 15, 8),
                    Block.box(13.5, 6, 6, 15.5, 15, 8), Block.box(3, 9, 2, 13, 16, 12));
            case WAFER_SAW -> Shapes.or(Block.box(9, 6, 5.5, 16, 13, 11.5), Block.box(7.5, 6, 2.5, 9.5, 16, 13),
                    Block.box(1, 6, 2.5, 7, 11, 12));
            case CONTACT_ALIGNER -> Shapes.or(Block.box(2, 6, 1.5, 14, 9, 12), Block.box(3, 10.5, 3, 13, 16, 13),
                    Block.box(0.5, 6, 2, 5.25, 14, 8));
            case WAFER_STEPPER -> Shapes.or(Block.box(0.5, 6, 1.5, 15.5, 8.5, 12.5),
                    Block.box(4, 8.5, 2, 12, 14.5, 10), Block.box(0, 6, 10, 16, 14.5, 13),
                    Block.box(0, 14.5, 3, 16, 16, 13));
            case EXCIMER_SCANNER -> Shapes.or(Block.box(0, 6, 1.5, 12, 13, 13), Block.box(1, 13, 3, 11, 16, 12),
                    Block.box(12, 6, 1.5, 16, 12.5, 12.5));
            case PROCESS_STATION -> Shapes.or(Block.box(4, 6, 1, 16, 15, 13), Block.box(0, 6, 2, 4, 14.75, 11.5));
            case ROM_BURNER -> Shapes.or(Block.box(7.5, 5, 2, 15.5, 7, 8.5), Block.box(0.5, 5, 9.5, 15.5, 14, 13));
            case CHIP_TESTER -> Shapes.or(Block.box(0, 6, 1, 12, 7.25, 13), Block.box(2, 7.25, 3, 10, 10.75, 11),
                    Block.box(7, 9.5, 11.25, 16, 16, 13), Block.box(12.5, 6, 2, 15.5, 9, 9.5));
            case COIL_WINDER -> Block.box(0, 6, 1, 16, 15, 13);
            case VACUUM_PUMP -> Block.box(0, 6, 3, 16, 16, 12);
            case WIRE_DRAWER -> Block.box(0, 6, 3, 16, 16, 13);
            case REEL_WINDER -> Block.box(1, 6, 3, 15, 15, 11);
        };
        return Shapes.or(kind == MachineKind.ROM_BURNER ? DESK : BASE, tool);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }

    public MachineKind kind() {
        return kind;
    }

    @Override
    protected MapCodec<MachineBlock> codec() {
        return CODEC;
    }

    @Override
    public Direction gridSide(BlockState state) {
        return state.getValue(FACING).getOpposite();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        // Le Menu vit sur le serveur ; le client en reçoit une copie et ouvre l'écran correspondant.
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
            serverPlayer.openMenu(machine);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Appelée quand l'état du bloc change ; si le bloc disparaît, son contenu tombe au sol. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
            machine.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return MachineBlockEntity.create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.MACHINE.get(),
                (tickLevel, pos, tickState, machine) -> machine.serverTick());
    }
}
