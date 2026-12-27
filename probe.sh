CP=$(gradle -q printCp | sed -n 's/^CP=//p')
echo "$CP" | tr ':' '\n' | grep -i -E 'minecraft|hud|key-mapping|lifecycle' 
MC=$(echo "$CP" | tr ':' '\n' | grep -i 'minecraft' | grep jar)
for j in $(echo "$CP" | tr ':' '\n' | grep -E 'minecraft|fabric-rendering|fabric-key|fabric-lifecycle'); do unzip -Z1 $j; done | grep class | grep -v '\$' \
 | grep -E 'GuiGraphics|GuiPipeline|RenderPipelines|DynamicTexture|TextureManager|NativeImage\.|/Identifier\.|KeyMapping|MouseButtonEvent|KeyEvent\.|MapColor|HudElement|HudRender|ClientTickEvents|ClientLifecycle|/Gui\.|DebugScreen|LevelData|Axis\.' 
show() { echo "=== $1"; javap -cp "$CP" "$1" | grep -E "${2:-.}" ; }
show net.minecraft.client.gui.GuiGraphicsExtractor ' (fill|blit|text|centeredText|outline|enableScissor|disableScissor|pose|guiWidth|guiHeight)\('
show net.minecraft.client.gui.screens.Screen '(extract|mouse|key|onClose|isPause|init\(|rebuildWidgets|addRenderableWidget|setInitialFocus|Screen\(| font| title| width| height| minecraft)'
show net.minecraft.client.Minecraft '(Screen|Overlay| gui;| options| level;| player;| font;| gameDirectory|getTextureManager|getSingleplayerServer|getCurrentServer|getDebug)'
show net.minecraft.client.gui.Gui '(Screen|screen|Debug|debug|hud|Hud)'
show net.minecraft.client.gui.Hud '(Hidden|hidden|Debug|debug)'
show net.minecraft.client.Options '(hideGui|getEffectiveRenderDistance)'
show net.minecraft.client.KeyMapping '(public net.minecraft.client.KeyMapping\(|consumeClick|matches)'
show 'net.minecraft.client.KeyMapping$Category'
show com.mojang.blaze3d.platform.NativeImage '(NativeImage\(|Pixel|writeToFile| read\()'
show net.minecraft.client.renderer.texture.DynamicTexture 'public'
show net.minecraft.client.renderer.texture.TextureManager '(register|release)'
show net.minecraft.world.level.material.MapColor
show 'net.minecraft.world.level.material.MapColor$Brightness'
show net.minecraft.client.multiplayer.ClientLevel '(Spawn|Respawn|hasChunk|getChunkSource)'
show net.minecraft.world.level.Level '(Spawn|Respawn|dimension|getHeight|getMinY|getMaxY)'
show net.minecraft.world.level.LevelHeightAccessor
show 'net.minecraft.world.level.storage.LevelData$RespawnData'
show net.minecraft.world.level.dimension.DimensionType 'eiling'
show net.minecraft.world.level.ChunkPos '( x\(| z\(| x;| z;)'
show net.minecraft.world.level.chunk.ChunkAccess '(getHeight|getBlockState)'
show net.minecraft.client.input.MouseButtonEvent
show net.minecraft.client.input.KeyEvent
show net.minecraft.resources.ResourceKey '(identifier|location)'
show net.minecraft.client.multiplayer.ServerData ' ip'
show net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
show net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
show net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
