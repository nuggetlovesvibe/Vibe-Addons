set +e
./gradlew -Pmc=26.3 compileJava -q > /dev/null 2>&1
J3=$(find ~/.gradle -name "minecraft-merged-deobf-26.3.jar" | head -1)
CP="$J3:$(find ~/.gradle/caches/modules-2 -name '*.jar' | grep -v sources | tr '\n' ':')"
echo "=== RENDERPEARL JARS"; find ~/.gradle/caches/modules-2 -name '*.jar' | grep -iE "pearl|blaze" 
for j in $(find ~/.gradle/caches/modules-2 -name '*.jar' | grep -iE "pearl|blaze" | grep -v sources); do echo "=== CLASSES $j"; jar tf "$j" | grep '\.class$' | sed 's/\.class$//'; done
jar tf "$J3" | grep '\.class$' | sed 's/\.class$//' > all3.txt
echo "=== JAVAP-P"
for c in $(cat .ci/javap.txt); do echo "##### $c"; javap -p -cp "$CP" "$c" 2>&1 | head -400; done
for n in $(cat .ci/mixtargets.txt); do for c in $(grep -E "/$n$" all3.txt | tr / .); do echo "##### $c"; javap -p -cp "$CP" "$c" 2>&1 | head -600; echo "##### CODE $c"; javap -c -p -cp "$CP" "$c" 2>&1 | grep -E "^  [a-z].*\(|invoke|getfield|putfield" | head -3000; done; done
for j in $(find ~/.gradle/caches/modules-2 -name '*.jar' | grep -iE "pearl" | grep -v sources); do for c in $(jar tf "$j" | grep '\.class$' | grep -E "pipeline|Primitive|DepthStencil|Topology" | sed 's/\.class$//' | tr / .); do echo "##### $c"; javap -p -cp "$CP" "$c" 2>&1 | head -200; done; done
echo "=== END"
