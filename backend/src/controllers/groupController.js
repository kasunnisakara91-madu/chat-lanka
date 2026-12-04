import { Group, GroupMember, Conversation, User, Message } from '../models/index.js';
import { uploadPrivateMediaBuffer, getSignedMediaUrl } from '../config/cloudinary.js';
import { fail, ok } from '../utils/response.js';

async function requireGroupMembership(groupId, userId) {
  return GroupMember.findOne({ groupId, userId });
}

export async function createGroup(req, res) {
  const { name, description = '', memberIds = [], settings = {} } = req.body;
  const uniqueMembers = Array.from(new Set([req.userId, ...memberIds.map(String)]));

  const validUsersCount = await User.countDocuments({ _id: { $in: uniqueMembers } });
  if (validUsersCount !== uniqueMembers.length) {
    return fail(res, 'One or more selected members do not exist.', 400);
  }

  const group = await Group.create({
    name: name.trim(),
    description: description.trim(),
    createdBy: req.user._id,
    admins: [req.user._id],
    settings: {
      onlyAdminsCanMessage: Boolean(settings.onlyAdminsCanMessage),
      onlyAdminsCanEditInfo: settings.onlyAdminsCanEditInfo ?? true,
      allowMemberInvite: Boolean(settings.allowMemberInvite),
    },
  });

  await GroupMember.insertMany(
    uniqueMembers.map((uid) => ({
      groupId: group._id,
      userId: uid,
      role: uid === req.userId ? 'admin' : 'member',
      addedBy: req.user._id,
    }))
  );

  const conversation = await Conversation.create({
    type: 'group',
    participants: uniqueMembers,
    groupId: group._id,
  });

  const sysMsg = await Message.create({
    conversationId: conversation._id,
    senderId: req.user._id,
    messageType: 'system',
    groupText: `${req.user.displayName} created group "${group.name}"`,
  });

  conversation.lastMessage = sysMsg._id;
  conversation.lastMessageAt = sysMsg.createdAt;
  await conversation.save();

  return ok(res, { group, conversationId: conversation._id.toString() }, 'Group created.', 201);
}

export async function listMyGroups(req, res) {
  const memberships = await GroupMember.find({ userId: req.user._id }).select('groupId role');
  const groupIds = memberships.map((m) => m.groupId);
  const groups = await Group.find({ _id: { $in: groupIds } }).sort({ updatedAt: -1 });
  const convs = await Conversation.find({ groupId: { $in: groupIds } }).select('_id groupId');
  const convMap = new Map(convs.map((c) => [c.groupId.toString(), c._id.toString()]));

  return ok(
    res,
    groups.map((g) => ({
      id: g._id.toString(),
      name: g.name,
      description: g.description,
      avatarUrl: g.avatarUrl,
      admins: g.admins.map((a) => a.toString()),
      settings: g.settings,
      conversationId: convMap.get(g._id.toString()) || null,
    }))
  );
}

export async function getGroupDetails(req, res) {
  const membership = await requireGroupMembership(req.params.id, req.user._id);
  if (!membership) return fail(res, 'You are not a member of this group.', 403);

  const [group, members, conv] = await Promise.all([
    Group.findById(req.params.id),
    GroupMember.find({ groupId: req.params.id }).populate(
      'userId',
      'username displayName profilePicture isOnline lastSeen privacySettings'
    ),
    Conversation.findOne({ groupId: req.params.id }).select('_id'),
  ]);
  if (!group) return fail(res, 'Group not found.', 404);

  return ok(res, {
    id: group._id.toString(),
    name: group.name,
    description: group.description,
    avatarUrl: group.avatarUrl,
    admins: group.admins.map((a) => a.toString()),
    settings: group.settings,
    conversationId: conv?._id.toString() || null,
    members: members
      .filter((m) => m.userId)
      .map((m) => ({
        role: m.role,
        joinedAt: m.joinedAt,
        user: m.userId.toPublicProfile(),
      })),
  });
}

export async function updateGroup(req, res) {
  const group = await Group.findById(req.params.id);
  if (!group) return fail(res, 'Group not found.', 404);

  const membership = await requireGroupMembership(group._id, req.user._id);
  if (!membership) return fail(res, 'Not a group member.', 403);

  const isAdmin = group.admins.some((a) => a.toString() === req.userId);
  if ((group.settings?.onlyAdminsCanEditInfo || req.body.settings) && !isAdmin) {
    return fail(res, 'Only group admins can update group settings or info.', 403);
  }

  if (req.body.name !== undefined) group.name = req.body.name.trim();
  if (req.body.description !== undefined) group.description = req.body.description.trim();
  if (req.body.settings) {
    group.settings = { ...group.settings.toObject(), ...req.body.settings };
  }
  await group.save();

  return ok(res, group, 'Group updated.');
}

export async function uploadGroupAvatar(req, res) {
  const group = await Group.findById(req.params.id);
  if (!group) return fail(res, 'Group not found.', 404);

  const isAdmin = group.admins.some((a) => a.toString() === req.userId);
  if (!isAdmin) return fail(res, 'Only group admins can change the group photo.', 403);
  if (!req.file) return fail(res, 'Image file required.', 400);

  const uploaded = await uploadPrivateMediaBuffer(req.file.buffer, {
    folder: `groups/${group._id}`,
    resourceType: 'image',
    mimeType: req.file.mimetype,
  });

  group.avatarPublicId = uploaded.publicId;
  group.avatarUrl = getSignedMediaUrl(uploaded.publicId, 'image', 7 * 24 * 3600) || '';
  await group.save();

  return ok(res, { avatarUrl: group.avatarUrl }, 'Group avatar updated.');
}

export async function addGroupMembers(req, res) {
  const { userIds = [] } = req.body;
  const group = await Group.findById(req.params.id);
  if (!group) return fail(res, 'Group not found.', 404);

  const membership = await requireGroupMembership(group._id, req.user._id);
  if (!membership) return fail(res, 'Not a group member.', 403);

  const isAdmin = group.admins.some((a) => a.toString() === req.userId);
  if (!isAdmin && !group.settings?.allowMemberInvite) {
    return fail(res, 'Only group admins can add members.', 403);
  }

  const validUsers = await User.find({ _id: { $in: userIds } }).select('_id');
  for (const u of validUsers) {
    await GroupMember.updateOne(
      { groupId: group._id, userId: u._id },
      { $setOnInsert: { role: 'member', addedBy: req.user._id, joinedAt: new Date() } },
      { upsert: true }
    );
  }

  await Conversation.updateOne(
    { groupId: group._id },
    { $addToSet: { participants: { $each: validUsers.map((u) => u._id) } } }
  );

  return ok(res, null, 'Members added.');
}

export async function removeGroupMember(req, res) {
  const { id: groupId, userId: targetUserId } = req.params;
  const group = await Group.findById(groupId);
  if (!group) return fail(res, 'Group not found.', 404);

  const isAdmin = group.admins.some((a) => a.toString() === req.userId);
  if (!isAdmin) return fail(res, 'Only group admins can remove members.', 403);
  if (targetUserId === group.createdBy.toString()) {
    return fail(res, 'Group creator cannot be removed.', 400);
  }

  await GroupMember.deleteOne({ groupId: group._id, userId: targetUserId });
  group.admins = group.admins.filter((a) => a.toString() !== targetUserId);
  await group.save();
  await Conversation.updateOne({ groupId: group._id }, { $pull: { participants: targetUserId } });

  return ok(res, null, 'Member removed.');
}

export async function toggleGroupAdmin(req, res) {
  const { id: groupId, userId: targetUserId } = req.params;
  const group = await Group.findById(groupId);
  if (!group) return fail(res, 'Group not found.', 404);

  const isAdmin = group.admins.some((a) => a.toString() === req.userId);
  if (!isAdmin) return fail(res, 'Only group admins can modify admin roles.', 403);

  const targetMembership = await GroupMember.findOne({ groupId: group._id, userId: targetUserId });
  if (!targetMembership) return fail(res, 'Target user is not in this group.', 404);

  const alreadyAdmin = group.admins.some((a) => a.toString() === targetUserId);
  if (alreadyAdmin) {
    if (group.admins.length <= 1) {
      return fail(res, 'Group must retain at least one administrator.', 400);
    }
    group.admins = group.admins.filter((a) => a.toString() !== targetUserId);
    targetMembership.role = 'member';
  } else {
    group.admins.push(targetUserId);
    targetMembership.role = 'admin';
  }

  await Promise.all([group.save(), targetMembership.save()]);
  return ok(res, { role: targetMembership.role }, 'Admin permissions updated.');
}

export async function leaveGroup(req, res) {
  const group = await Group.findById(req.params.id);
  if (!group) return fail(res, 'Group not found.', 404);

  await GroupMember.deleteOne({ groupId: group._id, userId: req.user._id });
  group.admins = group.admins.filter((a) => a.toString() !== req.userId);

  if (group.admins.length === 0) {
    const nextMember = await GroupMember.findOne({ groupId: group._id }).sort({ joinedAt: 1 });
    if (nextMember) {
      nextMember.role = 'admin';
      await nextMember.save();
      group.admins.push(nextMember.userId);
    }
  }
  await group.save();
  await Conversation.updateOne({ groupId: group._id }, { $pull: { participants: req.user._id } });

  return ok(res, null, 'You left the group.');
}
