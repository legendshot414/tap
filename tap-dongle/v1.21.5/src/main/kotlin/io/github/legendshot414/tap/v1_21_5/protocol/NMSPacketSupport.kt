/*
 * Copyright (C) 2023 Monun
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.legendshot414.tap.v1_21_5.protocol

import com.mojang.datafixers.util.Pair
import io.github.legendshot414.tap.protocol.*
import io.netty.buffer.Unpooled
import it.unimi.dsi.fastutil.ints.IntArrayList
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.game.*
import net.minecraft.world.entity.PositionMoveRotation
import net.minecraft.world.entity.Relative
import net.minecraft.world.phys.Vec3
import org.bukkit.craftbukkit.entity.CraftEntity
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector
import java.util.*
import net.minecraft.world.entity.EquipmentSlot as NMSEquipmentSlot

class NMSPacketSupport : PacketSupport {
    override val preferredMoveStrategy: MoveStrategy = MoveStrategy.RELATIVE

    companion object {
        /**
         * 라이브러리의 슬롯을 내부 슬롯으로 매핑해줍니다
         * */
        private fun EquipmentSlot.toNMS(): NMSEquipmentSlot {
            return when (this) {
                EquipmentSlot.HAND -> NMSEquipmentSlot.MAINHAND
                EquipmentSlot.OFF_HAND -> NMSEquipmentSlot.OFFHAND
                EquipmentSlot.FEET -> NMSEquipmentSlot.FEET
                EquipmentSlot.LEGS -> NMSEquipmentSlot.LEGS
                EquipmentSlot.CHEST -> NMSEquipmentSlot.CHEST
                EquipmentSlot.HEAD -> NMSEquipmentSlot.HEAD
                EquipmentSlot.BODY -> NMSEquipmentSlot.BODY
                EquipmentSlot.SADDLE -> NMSEquipmentSlot.SADDLE
            }
        }
    }

    override fun entityMetadata(entity: Entity): NMSPacketContainer {
        entity as CraftEntity

        val entityId = entity.entityId
        val entityData = entity.handle.entityData

        // nonDefaultValues가 null일때 ClientboundSetEntityDataPacket.pack(ClientboundSetEntityDataPacket.java:17) 에서 NPE 발생
        val packet = ClientboundSetEntityDataPacket(entityId, entityData.nonDefaultValues ?: emptyList())
        return NMSPacketContainer(packet)
    }


    override fun entityEquipment(entityId: Int, equipments: Map<EquipmentSlot, ItemStack>): NMSPacketContainer {
        val packet = ClientboundSetEquipmentPacket(entityId, equipments.map { entry ->
            Pair(entry.key.toNMS(), CraftItemStack.asNMSCopy(entry.value))
        })
        return NMSPacketContainer(packet)
    }

    /**
     * 객체를 지정 좌표로 이동시키는 메소드 입니다.
     * @param entityId 엔티티 ID
     * @param x 이동시킬 X 좌표
     * @param y 이동시킬 Y 좌표
     * @param z 이동시킬 Z 좌표
     * @param yaw 좌우 회전각
     * @param pitch 상하 회전각
     * @param onGround 지면에 있는지 여부
     * @return 엔티티 텔레포트 패킷
     */
    override fun entityTeleport(
        entityId: Int,
        x: Double,
        y: Double,
        z: Double,
        yaw: Float,
        pitch: Float,
        onGround: Boolean
    ): NMSPacketContainer {
        val change = PositionMoveRotation(
            Vec3(x, y, z),
            Vec3.ZERO,
            yaw,
            pitch
        )

        val packet = ClientboundEntityPositionSyncPacket(entityId, change, onGround)
        return NMSPacketContainer(packet)
    }

    override fun relEntityMove(
        entityId: Int,
        deltaX: Short,
        deltaY: Short,
        deltaZ: Short,
        onGround: Boolean
    ): NMSPacketContainer {
        val packet = ClientboundMoveEntityPacket.Pos(entityId, deltaX, deltaY, deltaZ, onGround)
        return NMSPacketContainer(packet)
    }

    override fun relEntityMoveLook(
        entityId: Int,
        deltaX: Short,
        deltaY: Short,
        deltaZ: Short,
        yaw: Float,
        pitch: Float,
        onGround: Boolean
    ): NMSPacketContainer {
        val packet = ClientboundMoveEntityPacket.PosRot(
            entityId,
            deltaX,
            deltaY,
            deltaZ,
            yaw.toProtocolDegrees().toByte(),
            pitch.toProtocolDegrees().toByte(),
            onGround
        )
        return NMSPacketContainer(packet)
    }

    override fun entityRotation(entityId: Int, yaw: Float, pitch: Float, onGround: Boolean): PacketContainer {
        return NMSPacketContainer(
            ClientboundMoveEntityPacket.Rot(
                entityId,
                yaw.toProtocolDegrees().toByte(),
                pitch.toProtocolDegrees().toByte(),
                onGround
            )
        )
    }

    /**
     * 객체의 고개를 회전시킵니다
     * @param entityId 엔티티 ID
     * @param yaw 좌우 회전각
     * @return 객체 고개 회전 패킷
     * */
    override fun entityHeadLook(entityId: Int, yaw: Float): NMSPacketContainer {
        val byteBuf = FriendlyByteBuf(Unpooled.buffer())
        byteBuf.writeVarInt(entityId)
        byteBuf.writeByte(yaw.toProtocolDegrees())

        return NMSPacketContainer(ClientboundRotateHeadPacket.STREAM_CODEC.decode(byteBuf))
    }

    override fun entityVelocity(entityId: Int, vector: Vector): NMSPacketContainer {
        val packet = ClientboundSetEntityMotionPacket(entityId, Vec3(vector.x, vector.y, vector.z))

        return NMSPacketContainer(packet)
    }

    /**
     * 이벤트 패킷을 생성합니다
     * @param entityId 엔티티 ID
     * @param data 이벤트 데이터
     * @return 이벤트 패킷
     * */
    override fun entityStatus(
        entityId: Int,
        data: Byte
    ): NMSPacketContainer {
        val byteBuf = FriendlyByteBuf(Unpooled.buffer())

        byteBuf.writeInt(entityId)
        byteBuf.writeByte(data.toInt())

        val packet = ClientboundEntityEventPacket.STREAM_CODEC.decode(byteBuf)
        return NMSPacketContainer(packet)
    }

    /**
     * 엔티티의 애니메이션을 재생시키는 패킷을 만듭니다
     * @param entityId 엔티티 ID
     * @param action 재생시킬 애니메이션(피격, 사망 ...)
     * @return 애니메이션 패킷
     * */
    override fun entityAnimation(
        entityId: Int,
        action: Int
    ): NMSPacketContainer {
        val byteBuf = FriendlyByteBuf(Unpooled.buffer())

        byteBuf.writeVarInt(entityId)
        byteBuf.writeByte(action)

        return NMSPacketContainer(ClientboundAnimatePacket.STREAM_CODEC.decode(byteBuf))
    }

    /**
     * 엔티티가 피격당할 때 피격 방향 표시하는 애니메이션 패킷을 만듭니다.
     * @param entityId 엔티티 ID
     * @param yaw 좌우 회전각
     * @return 피격 애니메이션 패킷
     * */
    override fun hurtAnimation(entityId: Int, yaw: Float): PacketContainer {
        val byteBuf = FriendlyByteBuf(Unpooled.buffer())

        byteBuf.writeVarInt(entityId)
        byteBuf.writeFloat(yaw)

        val packet = ClientboundHurtAnimationPacket.STREAM_CODEC.decode(byteBuf)
        return NMSPacketContainer(packet)
    }

    /**
     * 어떤 엔티티에 어떤 엔티티가 탑승했는지 클라이언트에 보내는 패킷을 만듭니다.
     * @param entityId 엔티티 ID
     * @param mountEntityIds 탑승한 엔티티 ID
     * @return 탑승한 엔티티 목록 패킷
     * */
    override fun mount(
        entityId: Int,
        mountEntityIds: IntArray
    ): NMSPacketContainer {
        val byteBuf = FriendlyByteBuf(Unpooled.buffer())

        byteBuf.writeVarInt(entityId)
        byteBuf.writeVarIntArray(mountEntityIds)

        val packet = ClientboundSetPassengersPacket.STREAM_CODEC.decode(byteBuf)
        return NMSPacketContainer(packet)
    }

    override fun takeItem(
        entityId: Int,
        collectorId: Int,
        stackAmount: Int
    ): NMSPacketContainer {
        val packet = ClientboundTakeItemEntityPacket(entityId, collectorId, stackAmount)
        return NMSPacketContainer(packet)
    }

    override fun removeEntity(
        entityId: Int
    ): NMSPacketContainer {
        val packet = ClientboundRemoveEntitiesPacket(entityId)
        return NMSPacketContainer(packet)
    }

    override fun removeEntities(vararg entityIds: Int): PacketContainer {
        return NMSPacketContainer(ClientboundRemoveEntitiesPacket(IntArrayList((entityIds))))
    }

    override fun containerSetSlot(containerId: Int, stateId: Int, slot: Int, item: ItemStack?): NMSPacketContainer {
        return NMSPacketContainer(
            ClientboundContainerSetSlotPacket(
                containerId,
                stateId,
                slot,
                CraftItemStack.asNMSCopy(item)
            )
        )
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun playerInfoAction(action: PlayerInfoAction, player: Player): PacketContainer {
        if (action == PlayerInfoAction.REMOVE) {
            return NMSPacketContainer(ClientboundPlayerInfoRemovePacket(listOf(player.uniqueId)))
        }

        when (action) {
            PlayerInfoAction.ADD -> ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER
            PlayerInfoAction.GAME_MODE -> ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE
            PlayerInfoAction.LATENCY -> ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY
            PlayerInfoAction.DISPLAY_NAME -> ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME
            else -> throw IllegalArgumentException("impossible")
        }.let { nmsAction ->
            return NMSPacketContainer(ClientboundPlayerInfoUpdatePacket(nmsAction, (player as CraftPlayer).handle))
        }
    }

    override fun playerInfoUpdate(action: PlayerInfoUpdateAction, player: Player): PacketContainer {
        return when (action) {
            PlayerInfoUpdateAction.ADD_PLAYER -> ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER
            PlayerInfoUpdateAction.INITIALIZE_CHAT -> ClientboundPlayerInfoUpdatePacket.Action.INITIALIZE_CHAT
            PlayerInfoUpdateAction.UPDATE_GAME_MODE -> ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE
            PlayerInfoUpdateAction.UPDATE_LISTED -> ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED
            PlayerInfoUpdateAction.UPDATE_LATENCY -> ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY
            PlayerInfoUpdateAction.UPDATE_DISPLAY_NAME -> ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME
        }.let { nmsAction ->
            NMSPacketContainer(ClientboundPlayerInfoUpdatePacket(nmsAction, (player as CraftPlayer).handle))
        }
    }

    override fun playerInfoRemove(list: List<UUID>): PacketContainer {
        return NMSPacketContainer(ClientboundPlayerInfoRemovePacket(list))
    }
}