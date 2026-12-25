package kr.smp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class SmpPlugin extends JavaPlugin {
    private Trade trade;

    @Override
    public void onDisable() {
        if (trade != null) trade.cancelAll(); // 거래창 아이템 돌려주기
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();

        // 월드보더: 모든 월드에 적용
        for (var world : getServer().getWorlds()) {
            var border = world.getWorldBorder();
            border.setCenter(getConfig().getDouble("border.center-x"), getConfig().getDouble("border.center-z"));
            border.setSize(getConfig().getDouble("border.size", 100000));
        }

        CombatManager combat = new CombatManager(this);
        TeleportManager teleport = new TeleportManager(this, combat);
        TotemManager totem = new TotemManager(this);
        BanListener ban = new BanListener(this);
        Economy economy = new Economy(this);
        Shop shop = new Shop(this, economy, combat);
        trade = new Trade(this, economy, combat);
        Market market = new Market(this, economy, combat);

        for (var listener : new org.bukkit.event.Listener[]{combat, teleport, totem, ban, economy, shop, trade, market,
                new Menu.Events(this, combat), new MainMenu(combat, shop, trade, market)}) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
        for (String name : new String[]{"home", "sethome", "delhome", "tpa", "tpaccept", "tpdeny"}) {
            getCommand(name).setExecutor(teleport);
        }
        getCommand("totemreset").setExecutor(totem);
        for (String name : new String[]{"home", "sethome", "delhome"}) {
            getCommand(name).setTabCompleter(teleport);
        }
        getCommand("pay").setExecutor(economy);
        getCommand("상점").setExecutor(shop);
        getCommand("유저상점").setExecutor(market);
        getCommand("tradeaccept").setExecutor(trade);
        getCommand("tradedeny").setExecutor(trade);

        // 1초마다: 컴뱃 남은 시간 표시, 금지 아이템 정리
        getServer().getScheduler().runTaskTimer(this, () -> {
            combat.tick();
            ban.tick();
            economy.tick();
        }, 20L, 20L);
    }

    static void msg(CommandSender to, String text, NamedTextColor color) {
        to.sendMessage(Component.text(text, color));
    }
}
