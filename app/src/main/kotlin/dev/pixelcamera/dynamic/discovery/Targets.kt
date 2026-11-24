package dev.pixelcamera.dynamic.discovery

import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import org.json.JSONObject

data class MethodRef(val owner: String, val name: String, val argument: String) {
    fun resolve(loader: ClassLoader): Method = Class.forName(owner, false, loader)
        .getDeclaredMethod(name, Class.forName(argument, false, loader)).apply {
            check(returnType == Boolean::class.javaPrimitiveType && !Modifier.isAbstract(modifiers))
            isAccessible = true
        }
    fun json() = JSONObject().put("owner", owner).put("name", name).put("argument", argument)
    companion object {
        fun read(j: JSONObject) = MethodRef(j.getString("owner"), j.getString("name"), j.getString("argument"))
    }
}

/** Never guess between multiple String fields. The upstream descriptor stores its key in one. */
fun keyField(type: Class<*>): Field? {
    val fields = generateSequence(type) { it.superclass }.takeWhile { it != Any::class.java }
        .flatMap { it.declaredFields.asSequence() }
        .filter { it.type == String::class.java && !Modifier.isStatic(it.modifiers) }.toList()
    return fields.singleOrNull()?.apply { isAccessible = true }
}

data class ScanResult(val targets: List<MethodRef>, val evidence: List<String>, val reason: String) {
    val resolved get() = targets.isNotEmpty()
    fun report() = buildString {
        appendLine(reason)
        evidence.forEach { appendLine(it) }
        targets.forEach { appendLine("${it.owner}.${it.name}(${it.argument}) : boolean") }
    }
}

internal fun selectReaderFamily(groups: Collection<Set<MethodRef>>): List<MethodRef>? =
    groups.filter { it.size in 2..4 }.singleOrNull()?.sortedBy { it.name }
