# Kit C de SiliciumCraft.   GCC : make          Clang et lld : make CLANG=1
# Le programme obtenu est copié dans le dossier du dessus, que lit le bouton « Importer » du terminal.
# The result is copied one folder up, where the terminal's Import button looks.

CROSS ?= riscv64-unknown-elf-
NAME = main
ARCH = -march=rv32i -mabi=ilp32
CFLAGS = $(ARCH) -Os -ffreestanding -fno-builtin -Wall -Wextra
LDFLAGS = -nostdlib -static -T link.ld
SOURCES = crt0.s runtime.c main.c

ifdef CLANG
CC = clang
OBJCOPY = llvm-objcopy
CFLAGS += --target=riscv32-unknown-elf
LDFLAGS += -fuse-ld=lld
else
CC = $(CROSS)gcc
OBJCOPY = $(CROSS)objcopy
CFLAGS += -fno-tree-loop-distribute-patterns
# libgcc pour les rares fonctions absentes de runtime.c. Si l'édition de liens la refuse : make LDLIBS=
LDLIBS = -lgcc
endif

all: $(NAME).elf

$(NAME).elf: $(SOURCES) siliciumcraft.h link.ld
	$(CC) $(CFLAGS) $(LDFLAGS) $(SOURCES) -o $@ $(LDLIBS)
	cp $@ ../$@

bin: $(NAME).elf
	$(OBJCOPY) -O binary $< $(NAME).bin
	cp $(NAME).bin ../$(NAME).bin

clean:
	rm -f $(NAME).elf $(NAME).bin

.PHONY: all bin clean
