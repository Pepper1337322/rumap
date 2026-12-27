CP=$(gradle -q printCp | sed -n 's/^CP=//p')
echo "--- cam"
javap -cp "$CP" net.minecraft.client.Camera | grep -v private
javap -cp "$CP" net.minecraft.client.renderer.GameRenderer | grep -i -E 'camera|fov|project'
