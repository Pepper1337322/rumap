CP=$(gradle -q printCp | sed -n 's/^CP=//p')
echo "--- tex"
javap -c -p -cp "$CP" 'net.minecraft.client.resources.MapTextureManager$MapInstance' | sed -n '/MapTextureManager$MapInstance(net/,/areturn\|return$/p'
javap -cp "$CP" net.minecraft.client.renderer.texture.TextureResources net.minecraft.client.renderer.texture.ExternalTextureProvider
javap -cp "$CP" net.minecraft.client.gui.components.debug.DebugScreenOverlay | grep -i show
