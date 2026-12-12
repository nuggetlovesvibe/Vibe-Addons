import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*

/**
 * Makes the Java sources for one Minecraft version.
 *
 * 1. Copies src/main/java, then src/mc<version>/java on top (a file there replaces the shared one).
 * 2. Version blocks in the shared code:
 *        //#if MC >= 26.3
 *        //$$ code for 26.3 and newer
 *        //#else
 *        code for older versions
 *        //#endif
 *    The branch that matches is uncommented, the others get "//$$ " in front. Operators: >= > <= < == !=.
 *    "//#elseif MC ..." is supported; blocks don't nest.
 * 3. versions/<version>.remap: "old -> new" per line ("old" alone deletes), plain text replacements in order.
 */
abstract class PreprocessTask extends DefaultTask {
	@InputDirectory @PathSensitive(PathSensitivity.RELATIVE)
	abstract DirectoryProperty getSource()

	@InputDirectory @Optional @PathSensitive(PathSensitivity.RELATIVE)
	abstract DirectoryProperty getOverlay()

	@InputFile @Optional @PathSensitive(PathSensitivity.RELATIVE)
	abstract RegularFileProperty getRemap()

	@Input
	abstract Property<String> getMc()

	@OutputDirectory
	abstract DirectoryProperty getOutput()

	@TaskAction
	void run() {
		File out = output.get().asFile
		out.deleteDir()
		out.mkdirs()
		List<String[]> remaps = []
		if (remap.isPresent() && remap.get().asFile.exists()) {
			remap.get().asFile.eachLine { l ->
				l = l.trim()
				if (l && !l.startsWith('#')) {
					int i = l.indexOf(' -> ')
					remaps << (i < 0 ? [l, ''] : [l.substring(0, i), l.substring(i + 4)]) as String[]
				}
			}
		}
		File ov = overlay.isPresent() ? overlay.get().asFile : null
		Set<String> overridden = [] as Set
		if (ov != null && ov.exists()) {
			ov.eachFileRecurse { f ->
				if (f.isFile()) {
					String rel = ov.toPath().relativize(f.toPath()).toString()
					overridden << rel
					write(new File(out, rel), process(f.getText('UTF-8'), rel, remaps))
				}
			}
		}
		File src = source.get().asFile
		src.eachFileRecurse { f ->
			if (f.isFile()) {
				String rel = src.toPath().relativize(f.toPath()).toString()
				if (!overridden.contains(rel)) {
					write(new File(out, rel), process(f.getText('UTF-8'), rel, remaps))
				}
			}
		}
	}

	private static void write(File f, String text) {
		f.parentFile.mkdirs()
		f.setText(text, 'UTF-8')
	}

	private String process(String text, String file, List<String[]> remaps) {
		if (!file.endsWith('.java')) {
			return text
		}
		def lines = text.split('\n', -1) as List<String>
		def result = []
		boolean inBlock = false
		boolean taken = false
		boolean active = true
		lines.eachWithIndex { String line, int i ->
			String t = line.trim()
			if (t.startsWith('//#if ')) {
				if (inBlock) throw new IllegalStateException("$file:${i + 1}: nested //#if")
				inBlock = true
				active = cond(t.substring(6), file, i)
				taken = active
				result << line
			} else if (t.startsWith('//#elseif ')) {
				if (!inBlock) throw new IllegalStateException("$file:${i + 1}: //#elseif without //#if")
				active = !taken && cond(t.substring(10), file, i)
				taken |= active
				result << line
			} else if (t == '//#else') {
				if (!inBlock) throw new IllegalStateException("$file:${i + 1}: //#else without //#if")
				active = !taken
				taken = true
				result << line
			} else if (t == '//#endif') {
				if (!inBlock) throw new IllegalStateException("$file:${i + 1}: //#endif without //#if")
				inBlock = false
				active = true
				result << line
			} else if (inBlock) {
				String indent = line.substring(0, line.length() - line.stripLeading().length())
				String body = line.stripLeading()
				boolean commented = body.startsWith('//$$')
				if (active && commented) {
					body = body.substring(4)
					if (body.startsWith(' ')) body = body.substring(1)
					result << indent + body
				} else if (!active && !commented && body) {
					result << indent + '//$$ ' + body
				} else {
					result << line
				}
			} else {
				result << line
			}
		}
		if (inBlock) throw new IllegalStateException("$file: missing //#endif")
		String s = result.join('\n')
		remaps.each { r -> s = s.replace(r[0], r[1]) }
		return s
	}

	private boolean cond(String c, String file, int i) {
		def m = c.trim() =~ /^MC\s*(>=|<=|==|!=|>|<)\s*([0-9.]+)$/
		if (!m.matches()) throw new IllegalStateException("$file:${i + 1}: bad condition '$c'")
		int cmp = compare(mc.get(), m.group(2))
		switch (m.group(1)) {
			case '>=': return cmp >= 0
			case '<=': return cmp <= 0
			case '>': return cmp > 0
			case '<': return cmp < 0
			case '==': return cmp == 0
			default: return cmp != 0
		}
	}

	private static int compare(String a, String b) {
		def x = a.tokenize('.')*.toInteger()
		def y = b.tokenize('.')*.toInteger()
		for (int i = 0; i < Math.max(x.size(), y.size()); i++) {
			int p = i < x.size() ? x[i] : 0
			int q = i < y.size() ? y[i] : 0
			if (p != q) return p <=> q
		}
		return 0
	}
}
