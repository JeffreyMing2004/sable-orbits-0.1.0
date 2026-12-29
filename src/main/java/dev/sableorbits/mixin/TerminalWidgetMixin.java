package dev.sableorbits.mixin;

import dan200.computercraft.client.render.text.FixedWidthFontRenderer;
import dan200.computercraft.core.terminal.Terminal;
import dan200.computercraft.core.terminal.TextBuffer;
import dan200.computercraft.core.util.Colour;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CC stores one byte per cell. Reflow Chinese text only while drawing the computer GUI. */
@Pseudo
@Mixin(targets = "dan200.computercraft.client.gui.widgets.TerminalWidget", remap = false)
abstract class TerminalWidgetMixin {
    @Shadow @Final private Terminal terminal;
    @Shadow @Final private int innerX;
    @Shadow @Final private int innerY;

    @Inject(method = "renderWidget", at = @At("TAIL"), require = 0)
    private void drawChinese(GuiGraphics gui, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        var font = Minecraft.getInstance().font;
        int w = FixedWidthFontRenderer.FONT_WIDTH;
        int h = FixedWidthFontRenderer.FONT_HEIGHT;
        for (int row = 0; row < terminal.getHeight(); row++) {
            var text = terminal.getLine(row);
            int first = 0;
            while (first < text.length() && han(text, first) == 0) first++;
            if (first == text.length()) continue;
            int end = text.length();
            while (end > first && text.charAt(end - 1) == ' ') end--;
            var foreground = terminal.getTextColourLine(row);
            var background = terminal.getBackgroundColourLine(row);
            int x = innerX + first * w, y = innerY + row * h;
            // Leave CC graphics and custom colour backgrounds to its own renderer.
            boolean plain = true;
            for (int col = first; col < end; col++) {
                if (background.charAt(col) != background.charAt(first)) plain = false;
                if (han(text, col) != 0) col += 2;
                // CraftOS print(...) separates its arguments with a literal tab.
                else if (text.charAt(col) != '\t' && (text.charAt(col) < 32 || text.charAt(col) > 126)) plain = false;
            }
            if (!plain) continue;
            gui.fill(x, y, innerX + end * w, y + h, color(background, first, Colour.BLACK));
            for (int col = first; col < end; col++) {
                char glyph = han(text, col);
                int cells = glyph == 0 ? 1 : 2;
                if (glyph == 0) glyph = text.charAt(col);
                if (glyph != ' ' && glyph != '\t') {
                    String letter = String.valueOf(glyph);
                    int fg = color(foreground, col, Colour.WHITE);
                    gui.drawString(font, letter, x + (cells * w - font.width(letter)) / 2, y, fg, false);
                }
                x += cells * w;
                if (cells == 2) col += 2;
            }
        }
    }

    private static char han(TextBuffer text, int col) {
        int first = text.charAt(col);
        if (first < 0xe4 || first > 0xe9 || col + 2 >= text.length()) return 0;
        int second = text.charAt(col + 1), third = text.charAt(col + 2);
        if ((second & 0xc0) != 0x80 || (third & 0xc0) != 0x80) return 0;
        char glyph = (char) ((first & 15) << 12 | (second & 63) << 6 | third & 63);
        return glyph >= 0x4e00 && glyph <= 0x9fff ? glyph : 0;
    }

    private int color(TextBuffer line, int col, Colour fallback) {
        return terminal.getPalette().getRenderColours(FixedWidthFontRenderer.getColour(line.charAt(col), fallback));
    }
}
