CP=$(gradle -q printCp | sed -n 's/^CP=//p')
MC=$(echo "$CP" | tr ':' '\n' | grep minecraft-merged)
echo "--- classes"; unzip -Z1 $MC | grep -E '^net/minecraft/client/renderer/texture/[^$]*class|com/mojang/blaze3d/platform/InputConstants'
show() { echo "=== $1"; javap -cp "$CP" $2 "$1" | grep -v -E '^ *(private|static \{)' ; }
for c in TextureProvider 'TextureProvider$IntermediaryResources' TextureHandle SimpleTexture ReloadableTexture AbstractTexture TextureManager; do show "net.minecraft.client.renderer.texture.$c"; done
for c in $(unzip -Z1 $MC | grep -E 'renderer/texture/[^/]*(Dynamic|Atlas)[^$]*class' | sed 's/.class//;s#/#.#g'); do show $c; done
show net.minecraft.client.gui.components.events.GuiEventListener
show com.mojang.blaze3d.platform.InputConstants | grep -E 'KEY_(M|B|N|EQUALS|EQUAL|MINUS|RETURN|ENTER|NUMPADENTER|KPENTER)\b|class|Type'
show net.minecraft.client.gui.GuiPipeline
echo "--- users of DynamicTexture-like API"
show net.minecraft.client.gui.components.PlayerFaceExtractor
show net.minecraft.client.resources.MapTextureManager
javap -c -p -cp "$CP" 'net.minecraft.client.resources.MapTextureManager' | grep -E 'invoke|new ' 
for c in $(unzip -Z1 $MC | grep -E '^net/minecraft/client/resources/MapTextureManager\$' | sed 's/.class//;s#/#.#g'); do echo "=== $c"; javap -c -p -cp "$CP" "$c" | grep -E 'class|invoke|new |public' ; done
show net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
show net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
show net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
