package kr.smp;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 상점(인챈트/음식/중요) 과 수선 부적 */
final class Shop implements Listener, CommandExecutor {
    private static final long CHARM_COOLDOWN_MS = 30 * 60 * 1000L;

    private final Economy economy;
    private final CombatManager combat;
    private final NamespacedKey charmKey;
    private final NamespacedKey charmUsedKey;

    private record Sale(Material material, long price) { }

    private record Product(long price, Supplier<ItemStack> item) { }

    Shop(SmpPlugin plugin, Economy economy, CombatManager combat) {
        this.economy = economy;
        this.combat = combat;
        this.charmKey = new NamespacedKey(plugin, "repair_charm");
        this.charmUsedKey = new NamespacedKey(plugin, "repair_charm_used");
    }

    // ---------- 상품 목록 ----------

    private static Product enchant(long price, Enchantment enchant, int level) {
        return new Product(price, () -> book(enchant, level));
    }

    private static Product stack(long price, Material material, int amount) {
        return new Product(price, () -> new ItemStack(material, amount));
    }

    private static final List<Product> BOOKS = List.of(
            // 공용
            enchant(500, Enchantment.MENDING, 1), enchant(150, Enchantment.UNBREAKING, 3),
            // 갑옷
            enchant(300, Enchantment.PROTECTION, 4), enchant(200, Enchantment.PROJECTILE_PROTECTION, 4),
            enchant(150, Enchantment.FIRE_PROTECTION, 4), enchant(150, Enchantment.FEATHER_FALLING, 4),
            enchant(150, Enchantment.RESPIRATION, 3), enchant(100, Enchantment.AQUA_AFFINITY, 1),
            enchant(150, Enchantment.DEPTH_STRIDER, 3),
            // 칼
            enchant(300, Enchantment.SHARPNESS, 5), enchant(150, Enchantment.SMITE, 5),
            enchant(300, Enchantment.LOOTING, 3), enchant(150, Enchantment.SWEEPING_EDGE, 3),
            enchant(250, Enchantment.FIRE_ASPECT, 2), enchant(100, Enchantment.KNOCKBACK, 2),
            // 도구
            enchant(200, Enchantment.EFFICIENCY, 5), enchant(400, Enchantment.FORTUNE, 3),
            enchant(200, Enchantment.SILK_TOUCH, 1),
            // 활, 석궁
            enchant(300, Enchantment.POWER, 5), enchant(100, Enchantment.PUNCH, 2),
            enchant(150, Enchantment.FLAME, 1), enchant(200, Enchantment.INFINITY, 1),
            enchant(100, Enchantment.QUICK_CHARGE, 3), enchant(150, Enchantment.MULTISHOT, 1),
            enchant(100, Enchantment.PIERCING, 4),
            // 삼지창, 낚싯대
            enchant(150, Enchantment.LOYALTY, 3), enchant(150, Enchantment.IMPALING, 5),
            enchant(50, Enchantment.LURE, 3), enchant(50, Enchantment.LUCK_OF_THE_SEA, 3));

    private static final List<Product> FOODS = List.of(
            stack(5, Material.BREAD, 32), stack(8, Material.BAKED_POTATO, 32),
            stack(10, Material.COOKED_BEEF, 32), stack(10, Material.COOKED_PORKCHOP, 32),
            stack(5, Material.CAKE, 1), stack(30, Material.GOLDEN_CARROT, 32),
            stack(40, Material.GOLDEN_APPLE, 8));

    private List<Product> important() {
        return List.of(
                stack(2, Material.DIAMOND, 1), stack(128, Material.DIAMOND, 64),
                stack(50, Material.NETHERITE_INGOT, 1), stack(500, Material.NETHERITE_INGOT, 10),
                stack(400, Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1),
                new Product(2000, Shop::elytra), stack(1500, Material.TRIDENT, 1),
                stack(300, Material.TOTEM_OF_UNDYING, 1), stack(30, Material.ENDER_PEARL, 16),
                new Product(30, Shop::rockets), new Product(400, this::charm),
                stack(200, Material.SHULKER_SHELL, 2));
    }

    private static final List<Sale> SALES = List.of(
            new Sale(Material.DIAMOND, 1), new Sale(Material.DIAMOND_BLOCK, 9),
            new Sale(Material.NETHERITE_INGOT, 25), new Sale(Material.NETHERITE_BLOCK, 225));

    private static ItemStack book(Enchantment enchant, int level) {
        ItemStack item = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) item.getItemMeta();
        meta.addStoredEnchant(enchant, level, false);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack elytra() {
        ItemStack item = new ItemStack(Material.ELYTRA);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    private static ItemStack rockets() {
        ItemStack item = new ItemStack(Material.FIREWORK_ROCKET, 64);
        FireworkMeta meta = (FireworkMeta) item.getItemMeta();
        meta.setPower(1);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack charm() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Menu.plain("수선 부적", NamedTextColor.AQUA));
        meta.lore(List.of(Menu.plain("우클릭: 입은 갑옷 내구도 전부 회복", NamedTextColor.GRAY),
                Menu.plain("쿨타임 30분, 1회용", NamedTextColor.GRAY)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(charmKey, PersistentDataType.BOOLEAN, true);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isCharm(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(charmKey);
    }

    // ---------- 상점 화면 ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (combat.inCombat(p)) {
            SmpPlugin.msg(p, "컴뱃 중에는 상점을 열 수 없습니다!", NamedTextColor.RED);
            return true;
        }
        open(p);
        return true;
    }

    void open(Player p) {
        Menu menu = new Menu(27, "상점");
        menu.button(11, Menu.icon(Material.ENCHANTED_BOOK, "인챈트 상점"),
                c -> openGoods(p, "인챈트 상점", BOOKS, false));
        menu.button(13, Menu.icon(Material.COOKED_BEEF, "음식 상점"),
                c -> openGoods(p, "음식 상점", FOODS, false));
        menu.button(15, Menu.icon(Material.DIAMOND, "중요 상점", "다이아/네더라이트 팔기도 여기"),
                c -> openGoods(p, "중요 상점", important(), true));
        p.openInventory(menu.getInventory());
    }

    private void openGoods(Player p, String title, List<Product> goods, boolean withSales) {
        Menu menu = new Menu(54, title);
        int slot = 0;
        if (withSales) {
            for (Sale sale : SALES) {
                menu.button(slot++, Menu.labeled(new ItemStack(sale.material()),
                        "팔기: 1개 " + sale.price() + "코인", "클릭 1개 / 쉬프트+클릭 전부"),
                        click -> sell(p, sale, click.isShiftClick()));
            }
            slot = 9; // 사기는 둘째 줄부터
        }
        for (Product product : new ArrayList<>(goods)) {
            menu.button(slot++, Menu.labeled(product.item().get(), "가격: " + product.price() + "코인"),
                    click -> buy(p, product));
        }
        menu.button(49, Menu.icon(Material.ARROW, "뒤로"), c -> open(p));
        p.openInventory(menu.getInventory());
    }

    private void sell(Player p, Sale sale, boolean all) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] items = inv.getStorageContents();
        long sold = 0;
        for (int i = 0; i < items.length; i++) {
            ItemStack item = items[i];
            // 이름을 붙이는 등 특수한 아이템은 팔지 않음
            if (item == null || item.getType() != sale.material() || item.hasItemMeta()) continue;
            int count = all ? item.getAmount() : 1;
            sold += count;
            item.setAmount(item.getAmount() - count);
            inv.setItem(i, item.getAmount() <= 0 ? null : item);
            if (!all) break;
        }
        if (sold == 0) {
            SmpPlugin.msg(p, "팔 아이템이 없습니다.", NamedTextColor.RED);
            return;
        }
        economy.add(p, sold * sale.price());
        SmpPlugin.msg(p, sold + "개를 팔아 " + (sold * sale.price()) + "코인을 받았습니다.", NamedTextColor.GREEN);
    }

    private void buy(Player p, Product product) {
        if (economy.get(p) < product.price()) {
            SmpPlugin.msg(p, "코인이 부족합니다.", NamedTextColor.RED);
            return;
        }
        if (p.getInventory().firstEmpty() == -1) {
            SmpPlugin.msg(p, "인벤토리에 빈 칸이 필요합니다.", NamedTextColor.RED);
            return;
        }
        economy.add(p, -product.price());
        p.getInventory().addItem(product.item().get());
        SmpPlugin.msg(p, "구매 완료!", NamedTextColor.GREEN);
    }

    // ---------- 수선 부적 (컴뱃 중에도 사용 가능) ----------

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        Action action = e.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack held = e.getItem();
        EquipmentSlot hand = e.getHand();
        if (hand == null || !isCharm(held)) return;
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);

        Player p = e.getPlayer();
        long now = System.currentTimeMillis();
        long last = p.getPersistentDataContainer().getOrDefault(charmUsedKey, PersistentDataType.LONG, 0L);
        long wait = last + CHARM_COOLDOWN_MS - now;
        if (wait > 0) {
            SmpPlugin.msg(p, "수선 부적 쿨타임: " + (wait / 60000) + "분 " + (wait / 1000 % 60) + "초", NamedTextColor.RED);
            return;
        }
        ItemStack[] armor = p.getInventory().getArmorContents();
        boolean repaired = false;
        for (ItemStack piece : armor) {
            if (piece == null || !(piece.getItemMeta() instanceof Damageable meta) || meta.getDamage() == 0) continue;
            meta.setDamage(0);
            piece.setItemMeta(meta);
            repaired = true;
        }
        if (!repaired) {
            SmpPlugin.msg(p, "수리할 갑옷이 없습니다.", NamedTextColor.RED);
            return;
        }
        p.getInventory().setArmorContents(armor);
        held.setAmount(held.getAmount() - 1);
        p.getInventory().setItem(hand, held.getAmount() <= 0 ? null : held);
        p.getPersistentDataContainer().set(charmUsedKey, PersistentDataType.LONG, now);
        SmpPlugin.msg(p, "갑옷 내구도가 모두 회복되었습니다!", NamedTextColor.AQUA);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (isCharm(e.getItemInHand())) e.setCancelled(true);
    }
}
