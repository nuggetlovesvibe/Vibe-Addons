set +e
./gradlew -Pmc=26.3 compileJava -q > /dev/null 2>&1
J=$(find ~/.gradle -name "minecraft-client.jar" | grep 26.3 | head -1)
J2=$(find ~/.gradle -name "minecraft-client.jar" | grep 26.2 | head -1)
for f in $(unzip -Z1 "$J" | grep -E "shaders/(core/(item|entity|rendertype_entity|position_color)|include/)" ); do echo "##### SHADER3 $f"; unzip -p "$J" "$f"; done
for f in $(unzip -Z1 "$J2" | grep -E "shaders/(core/(item|entity)\.|include/(globals|projection|light|fog|dynamictransforms))" ); do echo "##### SHADER2 $f"; unzip -p "$J2" "$f"; done
echo "=== END"
