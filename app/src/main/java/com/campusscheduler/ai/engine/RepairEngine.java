package com.campusscheduler.ai.engine;

import com.campusscheduler.ai.models.Classroom;
import com.campusscheduler.ai.models.TimeSlot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class RepairEngine {

    private static final int MAX_REPAIR_ROUNDS = 3;
    private static final int[][] VALID_LAB_PAIRS = {{2, 3}, {4, 5}, {6, 7}, {7, 8}};

    private static Gene findLabPartner(List<Gene> genes, Gene gene) {
        if (gene == null || gene.getTimeSlot() == null || gene.getClassSession() == null) return null;
        String day = gene.getTimeSlot().getDayOfWeek();
        String subKey = gene.getClassSession().getClassAssignmentId() != null
                ? gene.getClassSession().getClassAssignmentId()
                : gene.getClassSession().getSubjectName();
        String batch = gene.getClassSession().getBatch() != null ? gene.getClassSession().getBatch().trim().toUpperCase() : "ALL";
        String secKey = gene.getClassSession().getSemester() + "_" + gene.getClassSession().getSection();

        List<Gene> candidates = new ArrayList<>();
        for (Gene g : genes) {
            if (g == null || g == gene || g.isRetained() || g.getClassSession() == null || g.getTimeSlot() == null) continue;
            if (!g.getClassSession().isLab()) continue;
            String gDay = g.getTimeSlot().getDayOfWeek();
            String gSub = g.getClassSession().getClassAssignmentId() != null
                    ? g.getClassSession().getClassAssignmentId()
                    : g.getClassSession().getSubjectName();
            String gBatch = g.getClassSession().getBatch() != null ? g.getClassSession().getBatch().trim().toUpperCase() : "ALL";
            String gSec = g.getClassSession().getSemester() + "_" + g.getClassSession().getSection();
            if (day != null && day.equalsIgnoreCase(gDay)
                    && subKey != null && subKey.equals(gSub)
                    && batch.equals(gBatch)
                    && secKey.equals(gSec)) {
                candidates.add(g);
            }
        }
        if (candidates.isEmpty()) return null;
        int p = gene.getTimeSlot().getPeriodNumber();
        for (Gene c : candidates) {
            if (Math.abs(c.getTimeSlot().getPeriodNumber() - p) == 1) return c;
        }
        return candidates.get(0);
    }

    public static void repair(
            Chromosome chromosome,
            List<TimeSlot> availableSlots,
            List<Classroom> availableRooms) {

        if (chromosome == null || chromosome.getGenes() == null) {
            return;
        }

        if ((availableSlots == null || availableSlots.isEmpty())
                && (availableRooms == null || availableRooms.isEmpty())) {
            return;
        }

        ConstraintChecker.evaluateFitness(chromosome);

        if (chromosome.getHardViolations() == 0) {
            return;
        }

        // Build continuous 2-period lab slot pairs grouped by day
        List<TimeSlot[]> continuousLabPairs = new ArrayList<>();
        if (availableSlots != null) {
            Map<String, Map<Integer, TimeSlot>> slotsByDay = new HashMap<>();
            for (TimeSlot s : availableSlots) {
                if (s == null || s.isBreakSlot() || s.getDayOfWeek() == null) continue;
                slotsByDay.computeIfAbsent(s.getDayOfWeek(), k -> new HashMap<>()).put(s.getPeriodNumber(), s);
            }
            for (Map.Entry<String, Map<Integer, TimeSlot>> e : slotsByDay.entrySet()) {
                boolean isSat = "Saturday".equalsIgnoreCase(e.getKey());
                Map<Integer, TimeSlot> dMap = e.getValue();
                for (int[] pair : VALID_LAB_PAIRS) {
                    if (isSat && pair[1] > 5) continue;
                    TimeSlot s1 = dMap.get(pair[0]);
                    TimeSlot s2 = dMap.get(pair[1]);
                    if (s1 != null && s2 != null) {
                        continuousLabPairs.add(new TimeSlot[]{s1, s2});
                    }
                }
            }
        }

        for (int round = 0; round < MAX_REPAIR_ROUNDS; round++) {

            boolean improved = false;
            Set<Gene> processedLabs = new HashSet<>();

            for (Gene gene : chromosome.getGenes()) {

                if (gene == null || gene.isRetained()) {
                    continue;
                }

                boolean isLab = gene.getClassSession() != null && gene.getClassSession().isLab();
                if (isLab) {
                    if (processedLabs.contains(gene)) continue;
                    Gene partner = findLabPartner(chromosome.getGenes(), gene);
                    processedLabs.add(gene);
                    if (partner != null) processedLabs.add(partner);

                    int beforeHard = chromosome.getHardViolations();
                    double beforeFitness = chromosome.getFitness();

                    if (partner != null) {
                        for (TimeSlot[] pair : continuousLabPairs) {
                            if (sameSlot(pair[0], gene.getTimeSlot()) && sameSlot(pair[1], partner.getTimeSlot())) {
                                continue;
                            }
                            TimeSlot orig1 = gene.getTimeSlot();
                            TimeSlot orig2 = partner.getTimeSlot();
                            boolean firstHalf = orig1 != null && orig2 != null && orig1.getPeriodNumber() <= orig2.getPeriodNumber();
                            gene.setTimeSlot(firstHalf ? pair[0] : pair[1]);
                            partner.setTimeSlot(firstHalf ? pair[1] : pair[0]);
                            ConstraintChecker.evaluateFitness(chromosome);

                            if (isBetter(chromosome.getHardViolations(), chromosome.getFitness(), beforeHard, beforeFitness)) {
                                beforeHard = chromosome.getHardViolations();
                                beforeFitness = chromosome.getFitness();
                                improved = true;
                            } else {
                                gene.setTimeSlot(orig1);
                                partner.setTimeSlot(orig2);
                                ConstraintChecker.evaluateFitness(chromosome);
                            }
                            if (chromosome.getHardViolations() == 0) return;
                        }

                        if (availableRooms != null) {
                            for (Classroom cand : availableRooms) {
                                if (cand == null || !cand.isAvailable() || !cand.isHasLabEquipment()) continue;
                                if (sameRoom(cand, gene.getClassroom())) continue;
                                Classroom origR1 = gene.getClassroom();
                                Classroom origR2 = partner.getClassroom();
                                gene.setClassroom(cand);
                                partner.setClassroom(cand);
                                ConstraintChecker.evaluateFitness(chromosome);
                                if (isBetter(chromosome.getHardViolations(), chromosome.getFitness(), beforeHard, beforeFitness)) {
                                    beforeHard = chromosome.getHardViolations();
                                    beforeFitness = chromosome.getFitness();
                                    improved = true;
                                } else {
                                    gene.setClassroom(origR1);
                                    partner.setClassroom(origR2);
                                    ConstraintChecker.evaluateFitness(chromosome);
                                }
                                if (chromosome.getHardViolations() == 0) return;
                            }
                        }
                    }
                    continue;
                }

                int beforeHard = chromosome.getHardViolations();
                double beforeFitness = chromosome.getFitness();

                // -----------------------------
                // Try TimeSlot repairs for non-lab sessions
                // -----------------------------
                if (availableSlots != null) {

                    for (TimeSlot candidate : availableSlots) {

                        if (candidate == null || sameSlot(candidate, gene.getTimeSlot())) {
                            continue;
                        }

                        TimeSlot original = gene.getTimeSlot();

                        gene.setTimeSlot(candidate);
                        ConstraintChecker.evaluateFitness(chromosome);

                        if (isBetter(
                                chromosome.getHardViolations(),
                                chromosome.getFitness(),
                                beforeHard,
                                beforeFitness)) {

                            beforeHard = chromosome.getHardViolations();
                            beforeFitness = chromosome.getFitness();
                            improved = true;

                        } else {
                            gene.setTimeSlot(original);
                            ConstraintChecker.evaluateFitness(chromosome);
                        }

                        if (chromosome.getHardViolations() == 0) {
                            return;
                        }
                    }
                }

                // -----------------------------
                // Try Classroom repairs
                // -----------------------------
                if (availableRooms != null) {

                    for (Classroom candidate : availableRooms) {

                        if (candidate == null || !candidate.isAvailable()) {
                            continue;
                        }

                        if (sameRoom(candidate, gene.getClassroom())) {
                            continue;
                        }

                        Classroom original = gene.getClassroom();

                        gene.setClassroom(candidate);
                        ConstraintChecker.evaluateFitness(chromosome);

                        if (isBetter(
                                chromosome.getHardViolations(),
                                chromosome.getFitness(),
                                beforeHard,
                                beforeFitness)) {

                            beforeHard = chromosome.getHardViolations();
                            beforeFitness = chromosome.getFitness();
                            improved = true;

                        } else {
                            gene.setClassroom(original);
                            ConstraintChecker.evaluateFitness(chromosome);
                        }

                        if (chromosome.getHardViolations() == 0) {
                            return;
                        }
                    }
                }
            }

            if (!improved) {
                break;
            }
        }

        ConstraintChecker.evaluateFitness(chromosome);
    }

    private static boolean isBetter(
            int candidateHard,
            double candidateFitness,
            int currentHard,
            double currentFitness) {

        if (candidateHard < currentHard) {
            return true;
        }

        return candidateHard == currentHard
                && candidateFitness > currentFitness;
    }

    private static boolean sameSlot(TimeSlot a, TimeSlot b) {

        if (a == null || b == null) {
            return a == b;
        }

        if (a.getSlotId() != null && b.getSlotId() != null) {
            return a.getSlotId().equals(b.getSlotId());
        }

        return a == b;
    }

    private static boolean sameRoom(Classroom a, Classroom b) {

        if (a == null || b == null) {
            return a == b;
        }

        if (a.getId() != null && b.getId() != null) {
            return a.getId().equals(b.getId());
        }

        return a == b;
    }
}