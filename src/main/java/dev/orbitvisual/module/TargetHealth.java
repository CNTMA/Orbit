package dev.orbitvisual.module;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.chat.numbers.FixedFormat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.regex.Pattern;

public record TargetHealth(double value, double maximum, boolean percent) {
    private static final Pattern HEALTH = Pattern.compile(
            "(?iu)[❤♥♡💗💖]|health|hearts?|здоров[ьья]|серд(?:ц|е)|(?:^|[^\\p{L}])(?:hp|хп|жизни)(?:$|[^\\p{L}])");
    private static final Pattern NUMBER = Pattern.compile("[-+]?\\d+(?:[.,]\\d+)?");

    public static TargetHealth read(LivingEntity entity) {
        double maximum = entity.getMaxHealth();
        if (entity instanceof Player player) {
            var board = player.level().getScoreboard();
            var below = fromObjective(player, board.getDisplayObjective(DisplaySlot.BELOW_NAME), maximum);
            if (below != null) return below;
            var list = fromObjective(player, board.getDisplayObjective(DisplaySlot.LIST), maximum);
            if (list != null) return list;
        }
        return new TargetHealth(entity.getHealth(), maximum, false);
    }

    private static TargetHealth fromObjective(Player player, Objective objective, double maximum) {
        if (objective == null) return null;
        var score = player.level().getScoreboard().getPlayerScoreInfo(player, objective);
        if (score == null) return null;
        var format = score.numberFormat() != null ? score.numberFormat() : objective.numberFormat();
        if (format instanceof BlankFormat) return null;
        String title = ChatFormatting.stripFormatting(objective.getDisplayName().getString());
        boolean health = objective.getCriteria() == ObjectiveCriteria.HEALTH
                || objective.getRenderType() == ObjectiveCriteria.RenderType.HEARTS
                || HEALTH.matcher(title).find() || HEALTH.matcher(objective.getName()).find();
        boolean percent = title.contains("%");
        if (format instanceof FixedFormat fixed) {
            String text = ChatFormatting.stripFormatting(fixed.value().getString());
            if (!health && !HEALTH.matcher(text).find()) return null;
            var numbers = NUMBER.matcher(text);
            if (!numbers.find()) return null;
            double value = decimal(numbers.group());
            int end = numbers.end();
            percent |= text.contains("%");
            if (numbers.find()) {
                if (!text.substring(end, numbers.start()).strip().equals("/") || percent) return null;
                maximum = decimal(numbers.group());
                if (!(maximum > 0) || !Double.isFinite(maximum) || numbers.find()) return null;
            }
            if (!Double.isFinite(value) || value < 0) return null;
            return new TargetHealth(value, percent ? 100 : maximum, percent);
        }
        if (!health || score.value() < 0) return null;
        return new TargetHealth(score.value(), percent ? 100 : maximum, percent);
    }

    private static double decimal(String number) {
        return Double.parseDouble(number.replace(',', '.'));
    }

    public boolean known() {
        return Double.isFinite(value) && value >= 0;
    }

    public float fraction() {
        return known() && Double.isFinite(maximum) && maximum > 0 ? (float) Math.clamp(value / maximum, 0, 1) : 0;
    }
}
