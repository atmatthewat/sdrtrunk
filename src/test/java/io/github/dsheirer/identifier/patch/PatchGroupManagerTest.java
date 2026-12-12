/*
 * *****************************************************************************
 * Copyright (C) 2014-2026 Dennis Sheirer
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 * ****************************************************************************
 */
package io.github.dsheirer.identifier.patch;

import io.github.dsheirer.identifier.Identifier;
import io.github.dsheirer.identifier.radio.RadioIdentifier;
import io.github.dsheirer.identifier.talkgroup.TalkgroupIdentifier;
import io.github.dsheirer.module.decode.p25.identifier.patch.APCO25PatchGroup;
import io.github.dsheirer.module.decode.p25.identifier.radio.APCO25RadioIdentifier;
import io.github.dsheirer.module.decode.p25.identifier.talkgroup.APCO25Talkgroup;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Tests patch group membership when a talkgroup or radio moves from one patch group (supergroup) to another.
 */
public class PatchGroupManagerTest
{
    private static final long TIME = 1_000_000;
    private final PatchGroupManager mManager = new PatchGroupManager();

    private static TalkgroupIdentifier talkgroup(int value)
    {
        return APCO25Talkgroup.create(value);
    }

    /**
     * Patch group add message for the supergroup with the patched talkgroups.
     */
    private static PatchGroupIdentifier add(int supergroup, int... talkgroups)
    {
        PatchGroup patchGroup = new PatchGroup(talkgroup(supergroup));

        for(int talkgroup: talkgroups)
        {
            patchGroup.addPatchedTalkgroup(talkgroup(talkgroup));
        }

        return APCO25PatchGroup.create(patchGroup);
    }

    /**
     * Patch group add message for the supergroup with a regrouped radio.
     */
    private static PatchGroupIdentifier addRadio(int supergroup, int radio)
    {
        PatchGroup patchGroup = new PatchGroup(talkgroup(supergroup));
        patchGroup.addPatchedRadio(APCO25RadioIdentifier.createTo(radio));
        return APCO25PatchGroup.create(patchGroup);
    }

    /**
     * Patch group as a call to the supergroup would show it.
     */
    private PatchGroup call(int supergroup, long timestamp)
    {
        Identifier identifier = mManager.update(APCO25PatchGroup.create(supergroup), timestamp);
        return ((PatchGroupIdentifier)identifier).getValue();
    }

    @Test
    public void talkgroupMovedToAnotherPatchGroupLeavesTheFirst()
    {
        mManager.addPatchGroup(add(65001, 1001, 1002), TIME);

        //Talkgroup 1001 is pulled out of 65001 and patched into 65002.  The 65001 add now repeats without it.
        mManager.addPatchGroup(add(65002, 1001, 2001), TIME + 5_000);
        mManager.addPatchGroup(add(65001, 1002), TIME + 6_000);

        assertEquals(List.of(talkgroup(1002)), call(65001, TIME + 7_000).getPatchedTalkgroupIdentifiers(),
                "a call on 65001 should not show 1001 after 1001 was patched into 65002");
        assertEquals(List.of(talkgroup(1001), talkgroup(2001)), call(65002, TIME + 7_000).getPatchedTalkgroupIdentifiers());
    }

    @Test
    public void radioRegroupedIntoAnotherPatchGroupLeavesTheFirst()
    {
        RadioIdentifier radio = APCO25RadioIdentifier.createTo(123456);
        mManager.addPatchGroup(addRadio(65001, 123456), TIME);
        mManager.addPatchGroup(add(65001, 1001), TIME);
        mManager.addPatchGroup(addRadio(65002, 123456), TIME + 1_000);

        PatchGroup first = call(65001, TIME + 2_000);
        assertEquals(List.of(), first.getPatchedRadioIdentifiers());
        assertEquals(List.of(talkgroup(1001)), first.getPatchedTalkgroupIdentifiers());
        assertEquals(List.of(radio), call(65002, TIME + 2_000).getPatchedRadioIdentifiers());
    }

    @Test
    public void addsToTheSamePatchGroupKeepEarlierMembers()
    {
        //A patch group's members can arrive spread over several add messages.
        mManager.addPatchGroup(add(65001, 1001, 1002, 1003), TIME);
        mManager.addPatchGroup(add(65001, 1004), TIME + 1_000);

        assertEquals(List.of(talkgroup(1001), talkgroup(1002), talkgroup(1003), talkgroup(1004)),
                call(65001, TIME + 2_000).getPatchedTalkgroupIdentifiers());
    }

    @Test
    public void memberTalkgroupCallDoesNotChangeMembership()
    {
        //A member's call on its own talkgroup is not substituted and leaves the membership alone.
        mManager.addPatchGroup(add(65001, 1001, 1002), TIME);
        TalkgroupIdentifier member = talkgroup(1001);

        assertSame(member, mManager.update(member, TIME + 1_000));
        assertEquals(List.of(talkgroup(1001), talkgroup(1002)), call(65001, TIME + 2_000).getPatchedTalkgroupIdentifiers());
    }
}
