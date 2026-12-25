package kr.smp;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

/** Shift + F 메뉴 */
final class MainMenu implements Listener {
    private final CombatManager combat;
    private final Shop shop;
    private final Trade trade;
    private final Market market;

    MainMenu(CombatManager combat, Shop shop, Trade trade, Market market) {
        this.combat = combat;
        this.shop = shop;
        this.trade = trade;
        this.market = market;
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        // 컴뱃 중에는 평소처럼 손 바꾸기 (토템 교체)
        if (!p.isSneaking() || combat.inCombat(p)) return;
        e.setCancelled(true);
        Menu menu = new Menu(27, "메뉴");
        menu.button(11, Menu.icon(Material.EMERALD, "상점"), c -> shop.open(p));
        menu.button(13, Menu.icon(Material.CHEST, "트레이드"), c -> trade.openPlayerList(p));
        menu.button(15, Menu.icon(Material.GOLD_INGOT, "유저상점"), c -> market.open(p, 0));
        p.openInventory(menu.getInventory());
    }
}
