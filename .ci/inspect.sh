set +e
./gradlew -Pmc=26.3 compileJava -q > /dev/null 2>&1
./gradlew -Pmc=26.2 compileJava -q > /dev/null 2>&1
J3=$(find ~/.gradle -name "minecraft-merged-deobf-26.3.jar" | head -1)
J2=$(find ~/.gradle -name "minecraft-merged-deobf-26.2.jar" | head -1)
ALL=$(find ~/.gradle .gradle -name '*.jar' | grep -v sources)
RP=""
for j in $ALL; do if unzip -l "$j" 2>/dev/null | grep -q "com/mojang/renderpearl/"; then echo "RENDERPEARL IN $j"; RP="$RP:$j"; fi; done
LIBS=$(find ~/.gradle/caches/modules-2 -name '*.jar' | grep -v sources | tr '\n' ':')
CP3="$J3$RP:$LIBS"
CP2="$J2:$LIBS"
for j in $(echo $RP | tr ':' ' '); do echo "=== CLASSES $j"; unzip -Z1 "$j" | grep '\.class$' | grep -v '\$[0-9]' | sed 's/\.class$//'; done
for j in $(echo $RP | tr ':' ' '); do for c in $(unzip -Z1 "$j" | grep '\.class$' | grep -E "renderpearl/api/(pipeline|vertex)|Topology|DepthStencil|BlendFunction|CompareOp|PolygonMode|ColorTarget" | grep -v '\$[0-9]' | sed 's/\.class$//' | tr / .); do echo "##### $c"; javap -p -constants -cp "$CP3" "$c" 2>&1 | head -200; done; done
for c in $(cat .ci/full3.txt); do echo "##### FULL3 $c"; javap -c -l -p -cp "$CP3" "$c" 2>&1 | head -6000; done
for c in $(cat .ci/full2.txt); do echo "##### FULL2 $c"; javap -c -l -p -cp "$CP2" "$c" 2>&1 | head -6000; done
for c in $(cat .ci/javap.txt); do echo "##### P3 $c"; javap -p -constants -cp "$CP3" "$c" 2>&1 | head -400; done
echo "=== END"
