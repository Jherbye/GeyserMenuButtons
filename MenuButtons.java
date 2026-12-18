package me.menu;

import com.geysermenu.companion.api.GeyserMenuAPI;
import com.geysermenu.companion.api.MenuButton;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class MenuButtons extends JavaPlugin implements CommandExecutor {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.]{1,32}");
    private static final Pattern AMOUNT = Pattern.compile("\\d{1,12}(\\.\\d{1,2})?");

    private final List<String> registeredIds = new ArrayList<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (getCommand("menuaddon") != null) {
            getCommand("menuaddon").setExecutor(this);
        }
        // Wait a moment so the Companion has loaded and connected.
        Bukkit.getScheduler().runTaskLater(this, this::registerAll, 100L);
    }

    @Override
    public void onDisable() {
        unregisterAll();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            registerAll();
            sender.sendMessage("Menu buttons reloaded.");
            return true;
        }
        sender.sendMessage("Usage: /menuaddon reload");
        return true;
    }

    private void unregisterAll() {
        GeyserMenuAPI api = GeyserMenuAPI.getInstance();
        if (api != null) {
            for (String id : registeredIds) {
                api.unregisterButton(id);
            }
        }
        registeredIds.clear();
    }

    private void registerAll() {
        GeyserMenuAPI api = GeyserMenuAPI.getInstance();
        if (api == null) {
            getLogger().warning("GeyserMenu Companion not found. Buttons were not registered.");
            return;
        }

        unregisterAll();

        ConfigurationSection section = getConfig().getConfigurationSection("buttons");
        if (section == null) {
            getLogger().warning("No 'buttons' section in config.yml.");
            return;
        }

        for (String key : section.getKeys(false)) {
            ConfigurationSection b = section.getConfigurationSection(key);
            if (b == null) continue;

            String id = "menuaddon-" + key;
            String text = b.getString("text", key);
            int priority = b.getInt("priority", 100);
            String image = b.getString("image-url", "");
            String permission = b.getString("permission", "");
            String type = b.getString("type", "command");
            String command = b.getString("command", "");

            var builder = MenuButton.builder().id(id).text(text).priority(priority);

            if (!image.isEmpty()) {
                builder = builder.imageUrl(image);
            }
            if (!permission.isEmpty()) {
                builder = builder.condition(p -> ((Player) p).hasPermission(permission));
            }

            if (type.equalsIgnoreCase("pay")) {
                builder = builder.onClick((playerObj, session) -> openPayForm((Player) playerObj));
            } else if (!command.isEmpty()) {
                builder = builder.command(command);
            } else {
                getLogger().warning("Button '" + key + "' has no command or type. Skipped.");
                continue;
            }

            api.registerButton(builder.build());
            registeredIds.add(id);
        }

        getLogger().info("Registered " + registeredIds.size() + " Bedrock menu buttons.");
    }

    private void openPayForm(Player player) {
        GeyserMenuAPI api = GeyserMenuAPI.getInstance();
        if (api == null) return;

        api.createCustomMenu("Pay", player.getUniqueId())
            .label("Send money to another player:")
            .input("player", "Player name", "Enter name...", "")
            .input("amount", "Amount", "Enter amount...", "")
            .send(response -> {
                if (response.wasClosed()) return;

                String target = clean(response.getString("player"));
                String amount = clean(response.getString("amount"));

                if (!NAME.matcher(target).matches() || !AMOUNT.matcher(amount).matches()) {
                    Bukkit.getScheduler().runTask(this, () ->
                        player.sendMessage("Invalid player name or amount."));
                    return;
                }

                String cmd = getConfig().getString("pay-command", "pay %player% %amount%")
                    .replace("%player%", target)
                    .replace("%amount%", amount);

                Bukkit.getScheduler().runTask(this, () -> player.performCommand(cmd));
            });
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }
}
