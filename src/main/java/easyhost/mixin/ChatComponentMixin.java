package easyhost.mixin;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Копирует адрес e4mc в буфер обмена, когда он появляется в чате у хоста. */
@Mixin(ChatComponent.class)
public class ChatComponentMixin {
    @Unique
    private static final Pattern EASYHOST_ADDRESS = Pattern.compile("[a-z0-9-]+(\\.[a-z0-9-]+)*\\.e4mc\\.link");
    @Unique
    private String easyhost$last;

    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"))
    private void easyhost$copy(Component message, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.getSingleplayerServer() == null) return;
        Matcher m = EASYHOST_ADDRESS.matcher(message.getString());
        if (!m.find() || m.group().equals(easyhost$last)) return;
        easyhost$last = m.group();
        client.keyboardHandler.setClipboard(easyhost$last);
        client.execute(() -> client.gui.getChat().addMessage(Component.literal("Адрес скопирован, отправь другу (Ctrl+V)")));
    }
}
