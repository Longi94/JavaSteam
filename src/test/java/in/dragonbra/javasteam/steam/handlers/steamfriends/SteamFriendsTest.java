package in.dragonbra.javasteam.steam.handlers.steamfriends;

import in.dragonbra.javasteam.base.ClientMsg;
import in.dragonbra.javasteam.base.ClientMsgProtobuf;
import in.dragonbra.javasteam.base.IPacketMsg;
import in.dragonbra.javasteam.enums.*;
import in.dragonbra.javasteam.generated.*;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserver.CMsgClientAMGetPersonaNameHistory;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserver.CMsgClientChatInvite;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserver2.CMsgClientChatGetFriendMessageHistory;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserver2.CMsgClientChatGetFriendMessageHistoryForOfflineMessages;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserverFriends.*;
import in.dragonbra.javasteam.steam.CMClient;
import in.dragonbra.javasteam.steam.handlers.HandlerTestBase;
import in.dragonbra.javasteam.steam.handlers.steamfriends.callback.*;
import in.dragonbra.javasteam.types.SteamID;
import in.dragonbra.javasteam.util.stream.SeekOrigin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author lngtr
 * @since 2018-03-27
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class SteamFriendsTest extends HandlerTestBase<SteamFriends> {

    @Override
    protected SteamFriends createHandler() {
        return new SteamFriends();
    }

    @Test
    public void setPersonaName() {
        handler.setPersonaName("testname");

        ClientMsgProtobuf<CMsgClientChangeStatus.Builder> msg = verifySend(EMsg.ClientChangeStatus);

        assertEquals("testname", msg.getBody().getPlayerName());
    }

    @Test
    public void setPersonaState() {
        handler.setPersonaState(EPersonaState.Online);

        ClientMsgProtobuf<CMsgClientChangeStatus.Builder> msg = verifySend(EMsg.ClientChangeStatus);

        assertEquals(EPersonaState.Online.code(), msg.getBody().getPersonaState());
    }

    @Test
    public void sendChatMessage() throws UnsupportedEncodingException {
        SteamID testId = new SteamID(123456789L);
        handler.sendChatMessage(testId, EChatEntryType.ChatMsg, "testmessage");

        ClientMsgProtobuf<CMsgClientFriendMsg.Builder> msg = verifySend(EMsg.ClientFriendMsg);

        assertEquals(123456789L, msg.getBody().getSteamid());
        assertEquals("testmessage", msg.getBody().getMessage().toStringUtf8());
        assertEquals(EChatEntryType.ChatMsg.code(), msg.getBody().getChatEntryType());
    }

    @Test
    public void addFriend() {
        SteamID testId = new SteamID(123456789L);
        handler.addFriend(testId);

        ClientMsgProtobuf<CMsgClientAddFriend.Builder> msg = verifySend(EMsg.ClientAddFriend);

        assertEquals(123456789L, msg.getBody().getSteamidToAdd());

        handler.addFriend("testaccount");

        msg = verifySend(EMsg.ClientAddFriend);

        assertEquals("testaccount", msg.getBody().getAccountnameOrEmailToAdd());
    }

    @Test
    public void removeFriend() {
        SteamID testId = new SteamID(123456789L);
        handler.removeFriend(testId);

        ClientMsgProtobuf<CMsgClientRemoveFriend.Builder> msg = verifySend(EMsg.ClientRemoveFriend);

        assertEquals(123456789L, msg.getBody().getFriendid());
    }

    @Test
    public void joinChat() {
        SteamID testId = new SteamID(123456789L);
        testId.setAccountType(EAccountType.Chat);
        testId.setAccountInstance(SteamID.ChatInstanceFlags.CLAN.getCode());
        handler.joinChat(testId);

        ClientMsg<MsgClientJoinChat> msg = verifySend(EMsg.ClientJoinChat);

        assertEquals(testId, msg.getBody().getSteamIdChat());
    }

    @Test
    public void leaveChat() {
        SteamID testId = new SteamID(123456789L);
        testId.setAccountType(EAccountType.Chat);
        testId.setAccountInstance(SteamID.ChatInstanceFlags.CLAN.getCode());
        handler.leaveChat(testId);

        ClientMsg<MsgClientChatMemberInfo> msg = verifySend(EMsg.ClientChatMemberInfo);

        assertEquals(testId, msg.getBody().getSteamIdChat());
        assertEquals(EChatInfoType.StateChange, msg.getBody().getType());
    }

    @Test
    public void sendChatRoomMessage() throws IOException {
        SteamID testId = new SteamID(123456789L);
        testId.setAccountType(EAccountType.Chat);
        testId.setAccountInstance(SteamID.ChatInstanceFlags.CLAN.getCode());
        handler.sendChatRoomMessage(testId, EChatEntryType.ChatMsg, "testmessage");

        ClientMsg<MsgClientChatMsg> msg = verifySend(EMsg.ClientChatMsg);

        assertEquals(testId, msg.getBody().getSteamIdChatRoom());
        assertEquals(steamClient.getSteamID(), msg.getBody().getSteamIdChatter());
        assertEquals(EChatEntryType.ChatMsg, msg.getBody().getChatMsgType());

        msg.getPayload().seek(0, SeekOrigin.BEGIN);
        assertEquals("testmessage", msg.readNullTermString());
    }

    @Test
    public void inviteUserToChat() {
        SteamID userId = new SteamID(987654321L);
        SteamID chatId = new SteamID(123456789L);
        chatId.setAccountType(EAccountType.Chat);
        chatId.setAccountInstance(SteamID.ChatInstanceFlags.CLAN.getCode());
        handler.inviteUserToChat(userId, chatId);

        ClientMsgProtobuf<CMsgClientChatInvite.Builder> msg = verifySend(EMsg.ClientChatInvite);

        assertEquals(chatId.convertToUInt64(), msg.getBody().getSteamIdChat());
        assertEquals(userId.convertToUInt64(), msg.getBody().getSteamIdInvited());
    }

    @Test
    public void kickChatMember() {
        SteamID userId = new SteamID(987654321L);
        SteamID chatId = new SteamID(123456789L);
        chatId.setAccountType(EAccountType.Chat);
        chatId.setAccountInstance(SteamID.ChatInstanceFlags.CLAN.getCode());
        handler.kickChatMember(chatId, userId);

        ClientMsg<MsgClientChatAction> msg = verifySend(EMsg.ClientChatAction);

        assertEquals(chatId, msg.getBody().getSteamIdChat());
        assertEquals(userId, msg.getBody().getSteamIdUserToActOn());
        assertEquals(EChatAction.Kick, msg.getBody().getChatAction());
    }

    @Test
    public void banChatMember() {
        SteamID userId = new SteamID(987654321L);
        SteamID chatId = new SteamID(123456789L);
        chatId.setAccountType(EAccountType.Chat);
        chatId.setAccountInstance(SteamID.ChatInstanceFlags.CLAN.getCode());
        handler.banChatMember(chatId, userId);

        ClientMsg<MsgClientChatAction> msg = verifySend(EMsg.ClientChatAction);

        assertEquals(chatId, msg.getBody().getSteamIdChat());
        assertEquals(userId, msg.getBody().getSteamIdUserToActOn());
        assertEquals(EChatAction.Ban, msg.getBody().getChatAction());
    }

    @Test
    public void unbanChatMember() {
        SteamID userId = new SteamID(987654321L);
        SteamID chatId = new SteamID(123456789L);
        chatId.setAccountType(EAccountType.Chat);
        chatId.setAccountInstance(SteamID.ChatInstanceFlags.CLAN.getCode());
        handler.unbanChatMember(chatId, userId);

        ClientMsg<MsgClientChatAction> msg = verifySend(EMsg.ClientChatAction);

        assertEquals(chatId, msg.getBody().getSteamIdChat());
        assertEquals(userId, msg.getBody().getSteamIdUserToActOn());
        assertEquals(EChatAction.UnBan, msg.getBody().getChatAction());
    }

    @Test
    public void requestFriendInfo() {
        SteamID userId = new SteamID(987654321L);
        handler.requestFriendInfo(userId,
                EClientPersonaStateFlag.code(EnumSet.of(EClientPersonaStateFlag.Status, EClientPersonaStateFlag.PlayerName))
        );

        ClientMsgProtobuf<CMsgClientRequestFriendData.Builder> msg = verifySend(EMsg.ClientRequestFriendData);

        assertEquals(EClientPersonaStateFlag.code(EnumSet.of(EClientPersonaStateFlag.Status, EClientPersonaStateFlag.PlayerName)), msg.getBody().getPersonaStateRequested());
        assertEquals(987654321L, msg.getBody().getFriends(0));
        assertEquals(1, msg.getBody().getFriendsCount());
    }

    @Test
    public void ignoreFriend() {
        SteamID userId = new SteamID(987654321L);
        handler.ignoreFriend(userId);

        ClientMsg<MsgClientSetIgnoreFriend> msg = verifySend(EMsg.ClientSetIgnoreFriend);

        assertEquals(0x01, msg.getBody().getIgnore());
        assertEquals(userId, msg.getBody().getSteamIdFriend());
    }

    @Test
    public void requestProfileInfo() {
        SteamID userId = new SteamID(987654321L);
        handler.requestProfileInfo(userId);

        ClientMsgProtobuf<CMsgClientFriendProfileInfo.Builder> msg = verifySend(EMsg.ClientFriendProfileInfo);

        assertEquals(987654321L, msg.getBody().getSteamidFriend());
    }

    @Test
    public void requestMessageHistory() {
        SteamID userId = new SteamID(987654321L);
        handler.requestMessageHistory(userId);

        ClientMsgProtobuf<CMsgClientChatGetFriendMessageHistory.Builder> msg = verifySend(EMsg.ClientChatGetFriendMessageHistory);

        assertEquals(987654321L, msg.getBody().getSteamid());
    }

    @Test
    public void requestOfflineMessages() {
        handler.requestOfflineMessages();

        ClientMsgProtobuf<CMsgClientChatGetFriendMessageHistoryForOfflineMessages.Builder> msg = verifySend(EMsg.ClientChatGetFriendMessageHistoryForOfflineMessages);

        assertNotNull(msg);
    }

    @Test
    public void setFriendNickname() {
        SteamID userId = new SteamID(987654321L);
        handler.setFriendNickname(userId, "testnickname");

        ClientMsgProtobuf<CMsgClientSetPlayerNickname.Builder> msg = verifySend(EMsg.AMClientSetPlayerNickname);

        assertEquals(987654321L, msg.getBody().getSteamid());
        assertEquals("testnickname", msg.getBody().getNickname());
    }

    @Test
    public void requestAliasHistory() {
        SteamID userId = new SteamID(987654321L);
        handler.requestAliasHistory(userId);

        ClientMsgProtobuf<CMsgClientAMGetPersonaNameHistory.Builder> msg = verifySend(EMsg.ClientAMGetPersonaNameHistory);

        assertEquals(1, msg.getBody().getIdCount());
        assertEquals(1, msg.getBody().getIdsCount());
        assertEquals(987654321L, msg.getBody().getIds(0).getSteamid());
    }

    @Test
    public void handleFriendMsg() {
        IPacketMsg msg = getPacket(EMsg.ClientFriendMsgIncoming, true);

        handler.handleMsg(msg);

        FriendMsgCallback callback = verifyCallback();

        assertEquals("testmessage", callback.getMessage());
        assertEquals(new SteamID(123), callback.getSender());
    }

    @Test
    public void handleFriendEchoMsg() {
        IPacketMsg msg = getPacket(EMsg.ClientFriendMsgEchoToSender, true);

        handler.handleMsg(msg);

        FriendMsgEchoCallback callback = verifyCallback();

        assertEquals("testmessage", callback.getMessage());
        assertEquals(new SteamID(123), callback.getRecipient());
    }

    @Test
    public void handleFriendMessageHistoryResponse() {
        IPacketMsg msg = getPacket(EMsg.ClientChatGetFriendMessageHistoryResponse, true);

        handler.handleMsg(msg);

        FriendMsgHistoryCallback callback = verifyCallback();

        assertEquals(3, callback.getMessages().size());
        assertEquals(new SteamID(76561198817909313L), callback.getSteamID());
    }

    @Test
    public void handleFriendsList() {
        IPacketMsg msg = getPacket(EMsg.ClientFriendsList, true);

        handler.handleMsg(msg);

        FriendsListCallback callback = verifyCallback();

        assertEquals(2, callback.getFriendList().size());
        assertFalse(callback.isIncremental());
    }

    @Test
    public void handlePersonaState() {
        IPacketMsg msg = getPacket(EMsg.ClientPersonaState, true);

        handler.handleMsg(msg);

        PersonaStateCallback callback = verifyCallback();

        //assertEquals(1, callback.getPersonaStates().size());
        assertEquals(EPersonaState.Offline, callback.getState());
        assertEquals("klay", callback.getName());
    }

    private static IPacketMsg personaStatePacket(SteamID friendId, EnumSet<EClientPersonaStateFlag> flags, Integer personaState) {
        return personaStatePacket(friendId, flags, personaState, null);
    }

    private static IPacketMsg personaStatePacket(SteamID friendId, EnumSet<EClientPersonaStateFlag> flags, Integer personaState, Integer appId) {
        ClientMsgProtobuf<CMsgClientPersonaState.Builder> msg =
                new ClientMsgProtobuf<>(CMsgClientPersonaState.class, EMsg.ClientPersonaState);

        msg.getBody().setStatusFlags(EClientPersonaStateFlag.code(flags));

        CMsgClientPersonaState.Friend.Builder friend = CMsgClientPersonaState.Friend.newBuilder()
                .setFriendid(friendId.convertToUInt64())
                .setPlayerName("testfriend");
        if (personaState != null) {
            friend.setPersonaState(personaState);
        }
        if (appId != null) {
            friend.setGamePlayedAppId(appId)
                    .setGameid(appId)
                    .setGameName("testgame");
        }
        msg.getBody().addFriends(friend);

        return CMClient.getPacketMsg(msg.serialize());
    }

    private static final EnumSet<EClientPersonaStateFlag> PRESENCE_AND_GAME_FLAGS = EnumSet.of(
            EClientPersonaStateFlag.Status,
            EClientPersonaStateFlag.PlayerName,
            EClientPersonaStateFlag.Presence,
            EClientPersonaStateFlag.GameDataBlob
    );

    @Test
    public void presenceUpdateWithoutGameFieldsClearsCachedGame() {
        SteamID friendId = new SteamID(76561197960287930L);

        handler.handleMsg(personaStatePacket(friendId, PRESENCE_AND_GAME_FLAGS, EPersonaState.Online.code(), 440));
        verifyCallback();

        assertEquals(440, handler.getFriendGamePlayed(friendId).getAppID());
        assertEquals("testgame", handler.getFriendGamePlayedName(friendId));

        // A genuine presence update (persona_state present) after the friend quit the game,
        // with the game fields left out instead of sent as 0.
        handler.handleMsg(personaStatePacket(friendId, PRESENCE_AND_GAME_FLAGS, EPersonaState.Online.code()));
        verifyCallback();

        assertEquals(0, handler.getFriendGamePlayed(friendId).getAppID());
        assertEquals("", handler.getFriendGamePlayedName(friendId));
        assertEquals(EPersonaState.Online, handler.getFriendPersonaState(friendId));
    }

    @Test
    public void personaStateWithoutStateDoesNotResetCachedGame() {
        SteamID friendId = new SteamID(76561197960287930L);

        handler.handleMsg(personaStatePacket(friendId, PRESENCE_AND_GAME_FLAGS, EPersonaState.Online.code(), 440));
        verifyCallback();

        // A reply to ClientRequestFriendData: neither persona_state nor game fields on the wire.
        handler.handleMsg(personaStatePacket(friendId, PRESENCE_AND_GAME_FLAGS, null));
        verifyCallback();

        assertEquals(440, handler.getFriendGamePlayed(friendId).getAppID());
        assertEquals("testgame", handler.getFriendGamePlayedName(friendId));
        assertEquals(EPersonaState.Online, handler.getFriendPersonaState(friendId));
    }

    @Test
    public void personaStateWithoutStateDoesNotResetCachedState() {
        SteamID friendId = new SteamID(76561197960287930L);
        EnumSet<EClientPersonaStateFlag> flags = EnumSet.of(
                EClientPersonaStateFlag.Status,
                EClientPersonaStateFlag.PlayerName,
                EClientPersonaStateFlag.Presence,
                EClientPersonaStateFlag.GameDataBlob
        );

        // A genuine presence push: persona_state is present and Online.
        handler.handleMsg(personaStatePacket(friendId, flags, EPersonaState.Online.code()));

        PersonaStateCallback online = verifyCallback();
        assertTrue(online.getHasPersonaState());
        assertEquals(EPersonaState.Online, online.getState());
        assertEquals(EPersonaState.Online, handler.getFriendPersonaState(friendId));

        // A reply to ClientRequestFriendData: same flags, but persona_state absent on the wire.
        handler.handleMsg(personaStatePacket(friendId, flags, null));

        PersonaStateCallback profileOnly = verifyCallback();
        assertFalse(profileOnly.getHasPersonaState());
        assertEquals(EPersonaState.Offline, profileOnly.getState()); // unchanged default, kept for compatibility
        assertEquals("testfriend", profileOnly.getName());
        assertEquals(EPersonaState.Online, handler.getFriendPersonaState(friendId)); // cache must keep Online
    }

    @Test
    public void handleClanState() {
        IPacketMsg msg = getPacket(EMsg.ClientClanState, true);

        handler.handleMsg(msg);

        ClanStateCallback callback = verifyCallback();

        assertEquals(1, callback.getMemberTotalCount());
    }

    @Test
    public void handleFriendResponse() {
        IPacketMsg msg = getPacket(EMsg.ClientAddFriendResponse, true);

        handler.handleMsg(msg);

        FriendAddedCallback callback = verifyCallback();

        assertEquals(EResult.OK, callback.getResult());
    }

    @Test
    public void handleChatEnter() {
        IPacketMsg msg = getPacket(EMsg.ClientChatEnter, false);

        handler.handleMsg(msg);

        ChatEnterCallback callback = verifyCallback();

        assertEquals(new SteamID(123), callback.getChatID());
    }

    @Test
    public void handleChatMsg() {
        IPacketMsg msg = getPacket(EMsg.ClientChatMsg, false);

        handler.handleMsg(msg);

        ChatMsgCallback callback = verifyCallback();

        assertEquals(new SteamID(123), callback.getChatterID());
    }

    @Test
    public void handleChatMemberInfo() {
        IPacketMsg msg = getPacket(EMsg.ClientChatMemberInfo, false);

        handler.handleMsg(msg);

        ChatMemberInfoCallback callback = verifyCallback();

        assertEquals(new SteamID(123), callback.getChatRoomID());
        assertEquals(EChatInfoType.StateChange, callback.getType());
    }

    @Test
    public void handleChatRoomInfo() {
        IPacketMsg msg = getPacket(EMsg.ClientChatRoomInfo, false);

        handler.handleMsg(msg);

        ChatRoomInfoCallback callback = verifyCallback();

        assertEquals(new SteamID(123), callback.getChatRoomID());
    }

    @Test
    public void handleChatActionResult() {
        IPacketMsg msg = getPacket(EMsg.ClientChatActionResult, false);

        handler.handleMsg(msg);

        ChatActionResultCallback callback = verifyCallback();

        assertEquals(new SteamID(123), callback.getChatRoomID());
    }

    @Test
    public void handleChatInvite() {
        IPacketMsg msg = getPacket(EMsg.ClientChatInvite, true);

        handler.handleMsg(msg);

        ChatInviteCallback callback = verifyCallback();

        assertEquals(new SteamID(123), callback.getChatRoomID());
    }

    @Test
    public void handleIgnoreFriendResponse() {
        IPacketMsg msg = getPacket(EMsg.ClientSetIgnoreFriendResponse, false);

        handler.handleMsg(msg);

        IgnoreFriendCallback callback = verifyCallback();

        assertEquals(EResult.OK, callback.getResult());
    }

    @Test
    public void handleProfileInfoResponse() {
        IPacketMsg msg = getPacket(EMsg.ClientFriendProfileInfoResponse, true);

        handler.handleMsg(msg);

        ProfileInfoCallback callback = verifyCallback();

        assertEquals(EResult.OK, callback.getResult());
    }

    @Test
    public void handlePersonaChangeResponse() {
        IPacketMsg msg = getPacket(EMsg.ClientPersonaChangeResponse, true);

        handler.handleMsg(msg);

        PersonaChangeCallback callback = verifyCallback();

        assertEquals(EResult.OK, callback.getResult());
    }

    @Test
    public void handleNicknameList() {
        IPacketMsg msg = getPacket(EMsg.ClientPlayerNicknameList, true);

        handler.handleMsg(msg);

        NicknameListCallback callback = verifyCallback();

        assertTrue(callback.isIncremental());
        assertFalse(callback.isRemoval());
        assertEquals(1, callback.getNicknames().size());
        assertEquals("testnickname", callback.getNicknames().get(0).getNickname());
    }

    @Test
    public void handlePlayerNicknameResponse() {
        IPacketMsg msg = getPacket(EMsg.AMClientSetPlayerNicknameResponse, true);

        handler.handleMsg(msg);

        NicknameCallback callback = verifyCallback();

        assertEquals(EResult.OK, callback.getResult());
    }

    @Test
    public void handleAliasHistoryResponse() {
        IPacketMsg msg = getPacket(EMsg.ClientAMGetPersonaNameHistoryResponse, true);

        handler.handleMsg(msg);

        AliasHistoryCallback callback = verifyCallback();

        assertEquals(1, callback.getResponses().size());
        assertEquals(EResult.OK, callback.getResponses().get(0).getResult());
        assertEquals(10, callback.getResponses().get(0).getNames().size());
    }
}
