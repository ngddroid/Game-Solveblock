package com.ngstudio.solveblock.engine

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** A verified puzzle. [solution] is one optimal move list from the initial [cells]. */
class Level(
    val number: Int,
    val size: Int,
    val cells: IntArray,
    val par: Int,
    val solution: IntArray,
    val difficulty: Int,
    val seed: Long,
    val mechanics: Int = Mechanic.of(cells),
) {
    init {
        require(cells.size == size * size) { "cells must be size*size" }
    }

    fun copyCells(): IntArray = cells.copyOf()
}

/**
 * Binary level pack ("SBLV"): header, an offset table for random access, then records.
 * Record: size u8, par u8, mechanics u8, reserved u8, difficulty u16, seed i64,
 * cells (size*size × u16), solution (par × u16).
 */
object LevelCodec {
    private const val MAGIC = 0x53424C56 // "SBLV"
    private const val VERSION = 1

    fun encode(levels: List<Level>): ByteArray {
        val records = levels.map { encodeRecord(it) }
        val headerSize = 4 + 1 + 4 + 4 * levels.size
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).use { out ->
            out.writeInt(MAGIC)
            out.writeByte(VERSION)
            out.writeInt(levels.size)
            var offset = headerSize
            for (r in records) {
                out.writeInt(offset)
                offset += r.size
            }
            for (r in records) out.write(r)
        }
        return bos.toByteArray()
    }

    private fun encodeRecord(l: Level): ByteArray {
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).use { out ->
            out.writeByte(l.size)
            out.writeByte(l.par)
            out.writeByte(l.mechanics)
            out.writeByte(0)
            out.writeShort(l.difficulty.coerceIn(0, 65535))
            out.writeLong(l.seed)
            for (c in l.cells) out.writeShort(c)
            for (m in l.solution) out.writeShort(m)
        }
        return bos.toByteArray()
    }

    /** Random-access reader over a whole pack held in memory. */
    class Pack(private val data: ByteArray) {
        val count: Int

        init {
            val input = DataInputStream(data.inputStream())
            require(input.readInt() == MAGIC) { "Not a level pack" }
            require(input.readUnsignedByte() == VERSION) { "Unsupported level pack version" }
            count = input.readInt()
        }

        private fun offsetOf(index: Int): Int {
            val p = 9 + index * 4
            return ((data[p].toInt() and 0xFF) shl 24) or ((data[p + 1].toInt() and 0xFF) shl 16) or
                ((data[p + 2].toInt() and 0xFF) shl 8) or (data[p + 3].toInt() and 0xFF)
        }

        /** Level [number] is 1-based. */
        fun level(number: Int): Level {
            require(number in 1..count) { "Level $number out of range 1..$count" }
            val input = DataInputStream(data.inputStream(offsetOf(number - 1), data.size))
            val size = input.readUnsignedByte()
            val par = input.readUnsignedByte()
            val mechanics = input.readUnsignedByte()
            input.readUnsignedByte()
            val difficulty = input.readUnsignedShort()
            val seed = input.readLong()
            val cells = IntArray(size * size) { input.readUnsignedShort() }
            val solution = IntArray(par) { input.readUnsignedShort() }
            return Level(number, size, cells, par, solution, difficulty, seed, mechanics)
        }

        /** Cheap header-only read (for the level list: board size and mechanics). */
        fun sizeOf(number: Int): Int = data[offsetOf(number - 1)].toInt() and 0xFF
    }
}
