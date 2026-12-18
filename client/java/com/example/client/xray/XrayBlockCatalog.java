package com.example.client.xray;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Registry-backed searchable catalog of vanilla and modded blocks.
 * Selection and outline colors are client-side configuration data.
 */
public final class XrayBlockCatalog {
    public record Entry(Identifier id, Block block, String displayName) { }

    private XrayBlockCatalog() { }

    public static List<Entry> search(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Entry> result = new ArrayList<>();
        BuiltInRegistries.BLOCK.forEach(block -> {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (id == null) return;
            String name = block.getName().getString();
            String simpleName = id.getPath().replace('_', ' ').toLowerCase(Locale.ROOT);
            String localizedName = name.toLowerCase(Locale.ROOT);
            String aliases = aliasesFor(id.getPath());
            if (needle.isEmpty() || simpleName.contains(needle)
                    || localizedName.contains(needle) || aliases.contains(needle)
                    || id.getPath().toLowerCase(Locale.ROOT).contains(needle)) {
                result.add(new Entry(id, block, name));
            }
        });
        result.sort(Comparator.comparing(Entry::displayName, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    /** Common Russian names make the search useful without registry namespaces. */
    private static String aliasesFor(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        StringBuilder aliases = new StringBuilder();
        String[][] words = {
                {"diamond", "алмаз алмазная алмазная руда"},
                {"iron", "железо железная руда"},
                {"gold", "золото золотая руда"},
                {"coal", "уголь угольная руда"},
                {"copper", "медь медная руда"},
                {"lapis", "лазурит лазурная руда"},
                {"redstone", "редстоун красная пыль краснокаменная руда"},
                {"emerald", "изумруд изумрудная руда"},
                {"nether_quartz", "кварц кварцевая руда незерский кварц"},
                {"ancient_debris", "древние обломки незерит"},
                {"amethyst", "аметист"},
                {"spawner", "спавнер рассадник"},
                {"chest", "сундук сундуки"},
                {"barrel", "бочка бочки"},
                {"deepslate", "глубинный глубинная глубинные сланец"},
                {"nether_gold", "незерское золото"}
        };
        for (String[] pair : words) if (p.contains(pair[0])) aliases.append(' ').append(pair[1]);
        return aliases.toString();
    }

    public static Identifier idOf(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block);
    }
}
