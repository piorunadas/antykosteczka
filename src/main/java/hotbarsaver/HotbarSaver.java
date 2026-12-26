package hotbarsaver;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

public class HotbarSaver implements ClientModInitializer {
    private final Path file = FabricLoader.getInstance().getConfigDir().resolve("hotbarsaver.txt");
    private final String[] saved = new String[9];
    private int step = -1; // slot hotbara, ktory teraz przywracamy (-1 = nic)
    private int moved = 0;
    private int missing = 0;

    @Override
    public void onInitializeClient() {
        load();
        KeyBinding save = register("key.hotbarsaver.save", GLFW.GLFW_KEY_G);
        KeyBinding restore = register("key.hotbarsaver.restore", GLFW.GLFW_KEY_H);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (save.wasPressed()) save(client);
            while (restore.wasPressed()) {
                step = 0;
                moved = 0;
                missing = 0;
            }
            if (step >= 0) restoreStep(client);
        });
    }

    private static KeyBinding register(String name, int key) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyBinding(name, InputUtil.Type.KEYSYM, key, KeyBinding.Category.MISC));
    }

    // przedmiot rozpoznajemy po rodzaju i nazwie
    private static String id(ItemStack stack) {
        if (stack.isEmpty()) return "";
        return Registries.ITEM.getId(stack.getItem()) + "|" + stack.getName().getString().replace('\n', ' ');
    }

    private void save(MinecraftClient client) {
        if (client.player == null) return;
        for (int i = 0; i < 9; i++) saved[i] = id(client.player.getInventory().getStack(i));
        try {
            Files.write(file, Arrays.asList(saved), StandardCharsets.UTF_8);
        } catch (IOException e) {
            e.printStackTrace();
        }
        client.player.sendMessage(Text.literal("Hotbar zapisany"), true);
    }

    private void load() {
        Arrays.fill(saved, "");
        try {
            if (!Files.exists(file)) return;
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int i = 0; i < Math.min(9, lines.size()); i++) saved[i] = lines.get(i);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // jedno przelozenie na tick
    private void restoreStep(MinecraftClient client) {
        if (client.player == null || client.interactionManager == null) {
            step = -1;
            return;
        }
        var inventory = client.player.getInventory();
        while (step < 9) {
            int i = step++;
            if (saved[i].isEmpty() || saved[i].equals(id(inventory.getStack(i)))) continue;
            boolean found = false;
            for (int j = 0; j < 36; j++) {
                if (j == i || !saved[i].equals(id(inventory.getStack(j)))) continue;
                // nie zabieraj przedmiotu, ktory juz stoi na swoim miejscu
                if (j < 9 && saved[j].equals(saved[i])) continue;
                // sloty 0-8 w oknie ekwipunku maja numery 36-44
                int slot = j < 9 ? 36 + j : j;
                client.interactionManager.clickSlot(client.player.playerScreenHandler.syncId,
                        slot, i, SlotActionType.SWAP, client.player);
                found = true;
                break;
            }
            if (found) {
                moved++;
                return;
            }
            missing++;
        }
        step = -1;
        client.player.sendMessage(Text.literal("Przelozone: " + moved + ", nie znalezione: " + missing), true);
    }
}
