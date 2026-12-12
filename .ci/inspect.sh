set +e
./gradlew -Pmc=26.3 compileJava --continue -q > c263.log 2>&1
./gradlew -Pmc=26.2 compileJava -q > /dev/null 2>&1
echo "=== JARS"; find ~/.gradle .gradle -name "*.jar" 2>/dev/null | grep -iE "minecraft-(merged|client|common)|minecraft.*26\.[23]" | head -20
J3=$(find ~/.gradle .gradle -name "*.jar" 2>/dev/null | grep -E "26\.3" | grep -iE "minecraft-(merged|client)" | head -1)
J2=$(find ~/.gradle .gradle -name "*.jar" 2>/dev/null | grep -E "26\.2" | grep -iE "minecraft-(merged|client)" | head -1)
echo "J3=$J3 J2=$J2"
jar tf "$J3" | grep '\.class$' | grep -v '\$' | sed 's/\.class$//' | sort > c3.txt
jar tf "$J2" | grep '\.class$' | grep -v '\$' | sed 's/\.class$//' | sort > c2.txt
echo "=== REMOVED (in 26.2, not 26.3), client/blaze3d/entity"; comm -23 c2.txt c3.txt | grep -E "blaze3d|client|entity|platform" 
echo "=== ADDED"; comm -13 c2.txt c3.txt | grep -E "blaze3d|client|entity|platform"
echo "=== ALL blaze3d 26.3"; grep blaze3d c3.txt
echo "=== LIBS"; find ~/.gradle/caches/modules-2 -name "*.jar" | grep -iE "lwjgl|sdl" | sed 's#.*/##' | sort -u
for c in $(cat .ci/javap.txt 2>/dev/null); do echo "=== JAVAP $c"; javap -p -cp "$J3" "$c" 2>&1 | head -150; done
echo "=== ERRORS"; grep -E "error:|warning:" -A2 c263.log | head -1500
