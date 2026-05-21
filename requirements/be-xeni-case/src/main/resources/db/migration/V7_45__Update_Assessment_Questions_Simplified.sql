-- Replace assessment questions with simplified v2 questionnaires (7 questions per visa type).
-- Sources: docs/requirements/questionnaires/*.json (v1.0.0, maxQuestions=7)

-- Remove all existing questions and re-seed
DELETE FROM legalcase.assessment_questions;

-- =============================================
-- Naturalisation Questions (NAT-01 to NAT-07)
-- =============================================

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-01', 'When was the applicant granted Indefinite Leave to Remain (ILR) or settled status, and is it still valid?', 'ILR Status Verification', 'SELECT',
'["ILR granted within the last 2 years — still valid","ILR granted 2-5 years ago — still valid","ILR granted more than 5 years ago — continuous residence maintained","ILR may have lapsed (absent from UK for 2+ years)","EU Settlement Scheme — settled status","Not yet granted ILR — premature application"]',
'NATURALISATION', 1, false, 'ILR lapses after 2 years continuous absence. The Form AN asks for ILR date but does not assess whether it remains valid. Lapsed ILR means the applicant must reapply for ILR before naturalising.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-02', 'Which naturalisation route applies — Section 6(1) (general) or Section 6(2) (spouse of British citizen)?', 'Qualifying Period', 'SELECT',
'["Section 6(1) — 5 years residence, 12 months since ILR","Section 6(2) — 3 years residence, married to British citizen","Unsure which section applies","May not meet either qualifying period yet"]',
'NATURALISATION', 2, false, 'Section 6(1) requires 5 years residence and 12 months ILR. Section 6(2) requires only 3 years and reduces absence thresholds. The Form AN captures dates but does not assess which statutory route applies or whether the qualifying period is met.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-03', 'What is the applicant''s total number of days absent from the UK during the qualifying period?', 'Absence Calculation', 'SELECT',
'["Under 270 days (Section 6(1)) or under 270 days (Section 6(2)) — comfortably within limits","Close to the 450-day limit (Section 6(1)) — needs precise calculation","Close to the 270-day limit (Section 6(2)) — needs precise calculation","May exceed absence limits — discretion needed","Unsure — travel records need reconstruction"]',
'NATURALISATION', 3, false, 'Section 6(1) allows max 450 days absence in 5 years; Section 6(2) allows max 270 days in 3 years. The Form AN records travel dates but does not calculate totals or assess whether limits are breached, which requires careful passport-by-passport reconstruction.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-04', 'Has the applicant been absent from the UK for more than 90 days in the 12 months immediately before the application?', 'Absence Calculation', 'SELECT',
'["No — fewer than 90 days absent in last 12 months","Close to the 90-day limit — needs precise count","Yes — exceeded 90 days but has strong discretionary grounds","Yes — significantly exceeded, may need to delay application","Unsure — need to check travel records"]',
'NATURALISATION', 4, false, 'The 90-day rule for the final 12 months is a separate requirement from the overall absence limit. Breaching it is the most common reason for naturalisation delays. The Form AN captures dates but does not flag this specific threshold.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-05', 'Has the applicant always been fully compliant with HMRC tax obligations (self-assessment filed, PAYE correct, no undeclared income)?', 'Good Character — Tax', 'SELECT',
'["Fully compliant — all tax obligations met","Minor issue — late filing but now up to date","Outstanding tax liability or unfiled returns","Undeclared income or cash-in-hand work","Unsure — needs to check with HMRC"]',
'NATURALISATION', 5, false, 'Tax non-compliance is a good character failure ground. The Home Office cross-checks with HMRC. The Form AN asks about character generally but does not specifically probe tax compliance, which is one of the most common good character refusal reasons.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-06', 'Has the applicant passed the Life in the UK test?', 'Knowledge Requirements', 'SELECT',
'["Yes — passed and certificate available","Not yet taken — planning to book","Previously failed — needs to retake","Exempt — age 65+ or physical/mental condition","Unsure about exemption eligibility"]',
'NATURALISATION', 6, false, 'Life in the UK test is mandatory unless exempt. The Form AN asks for the certificate number but does not assess readiness or exemption eligibility. Booking delays can hold up the entire application.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-07', 'Are there any complications in the applicant''s immigration history that could affect the naturalisation application (e.g., previous overstays, conditions breached, enforcement action)?', 'Immigration History Complications', 'SELECT',
'["Clean immigration history — no issues","Minor historical issue (e.g., brief overstay, now regularised)","Previous enforcement action (removal, deportation order)","Conditions breached during previous leave (e.g., worked without permission)","Multiple immigration issues — complex history"]',
'NATURALISATION', 7, false, 'Immigration history forms part of the good character assessment for naturalisation. The Form AN asks about previous applications but does not assess the severity of historical issues or whether they constitute a good character bar.');

-- =============================================
-- Partner Outside UK Questions (POU-01 to POU-07)
-- =============================================

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-01', 'How and when did the UK sponsor obtain their settled status (British citizenship, ILR, or EU settled status)?', 'Sponsor Immigration Status', 'SELECT',
'["British citizen by birth","Naturalised British citizen","ILR holder — granted within the last 2 years","ILR holder — granted more than 2 years ago","EU Settlement Scheme — settled status","Unsure of sponsor''s exact immigration history"]',
'PARTNER_OUTSIDE_UK_VISA', 1, false, 'The UKVI form asks if the sponsor is ''settled'' but not the route or timing. A recently-granted ILR via a different partner raises serial sponsorship concerns. Naturalisation date affects Section 6(2) eligibility for the applicant''s future citizenship.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-02', 'What types of evidence can the couple provide to demonstrate a genuine and subsisting relationship?', 'Genuine Relationship Evidence', 'MULTI_SELECT',
'["Photographs together across different occasions","Communication evidence (messages, call logs, video call history)","Evidence of visits to each other''s countries","Joint financial commitments (transfers, shared expenses)","Correspondence from third parties acknowledging the relationship","Marriage/civil partnership certificate","Evidence of cohabitation (if applicable)"]',
'PARTNER_OUTSIDE_UK_VISA', 2, false, 'The UKVI form captures relationship dates but not the evidence inventory. The quality and variety of evidence directly affects refusal risk, particularly for relationships formed online or across distances.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-03', 'Which financial category will be relied upon to meet the minimum income requirement (currently GBP 29,000)?', 'Financial Requirement', 'SELECT',
'["Category A — Sponsor''s salaried employment (6+ months with same employer)","Category B — Sponsor''s salaried employment (variable income, 12-month average)","Category C — Non-employment income (pension, rental, dividends)","Category D — Cash savings (GBP 62,500+ above any threshold shortfall)","Category F — Self-employment income","Combination of categories"]',
'PARTNER_OUTSIDE_UK_VISA', 3, false, 'Each financial category has different evidence requirements and compliance risks. The UKVI form collects income figures but does not assess which category applies or whether evidence will meet the specific category rules.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-04', 'Are there any complications with the sponsor''s financial evidence (e.g., recent job change, self-employment, cash-in-hand work, overseas income)?', 'Financial Requirement', 'SELECT',
'["No complications — straightforward salaried employment","Recent job change (within last 6 months)","Self-employed with complex accounts","Multiple income sources or overseas income","Cash-in-hand or informal employment","Currently unemployed — relying on savings or other income"]',
'PARTNER_OUTSIDE_UK_VISA', 4, false, 'Financial complications are the leading cause of partner visa refusals. The UKVI form captures income amounts but not the complexity factors that determine whether evidence will be ECO-compliant.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-05', 'Does the applicant have the required English language evidence (CEFR A1 for entry clearance)?', 'English Language', 'SELECT',
'["SELT test passed (approved provider)","Exempt — national of majority English-speaking country","Exempt — academic qualification taught in English (with ECCTIS confirmation)","Not yet taken the test","Previously failed the test"]',
'PARTNER_OUTSIDE_UK_VISA', 5, false, 'The UKVI form asks about English ability but not the readiness status of evidence. Missing or invalid English language evidence is a common and easily avoidable refusal ground.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-06', 'Are there any undisclosed issues that could trigger refusal on suitability grounds (e.g., previous use of deception, false documents, undisclosed relationships, or failure to disclose material facts)?', 'Suitability / Para 322(5)', 'SELECT',
'["No suitability concerns","Possible concern — inconsistency in previous applications","Known issue — previously used incorrect information","Serious concern — deception or false documents involved"]',
'PARTNER_OUTSIDE_UK_VISA', 6, false, 'Paragraph 322(5) deception grounds and Section S-EC.2.2 suitability criteria can result in mandatory refusal and re-entry bans. The form asks general character questions but does not probe for the specific deception risks that lawyers must assess.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-07', 'Are there dependant children included in this application, and if so, are there any custody or consent issues?', 'Dependants', 'SELECT',
'["No dependant children","Dependant children included — no custody issues","Dependant children included — sole custody obtained","Dependant children included — consent from other parent required","Dependant children included — custody dispute ongoing"]',
'PARTNER_OUTSIDE_UK_VISA', 7, false, 'Dependant children with custody complications can delay or prevent applications. The UKVI form asks for child details but does not assess consent or custody risk which affects case strategy.');

-- =============================================
-- Skilled Worker Questions (SW-01 to SW-07)
-- =============================================

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-01', 'What is the current status of the Certificate of Sponsorship (CoS)?', 'Certificate of Sponsorship', 'SELECT',
'["Defined CoS assigned — ready to use","Undefined CoS assigned — ready to use","CoS requested but not yet assigned by employer","Employer has not yet started the CoS process","Previous CoS expired or cancelled"]',
'SKILLED_WORKER', 1, false, 'Applications cannot proceed without a valid CoS. Defined CoS (for entry clearance) requires Home Office allocation; undefined CoS (for in-UK switching) is assigned directly. The UKVI form asks for the CoS reference but not its current status or readiness.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-02', 'Is the information on the CoS accurate and consistent with the applicant''s actual role, salary, and qualifications?', 'Certificate of Sponsorship', 'SELECT',
'["Yes — all CoS details verified and accurate","Minor discrepancies — job title or SOC code may need checking","Salary on CoS may not match actual offer or payslips","Unsure — have not reviewed the CoS details yet"]',
'SKILLED_WORKER', 2, false, 'CoS errors are a common refusal ground and cannot be corrected after submission. Discrepancies between the CoS and supporting evidence trigger credibility concerns. The UKVI form accepts the CoS reference but does not verify consistency.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-03', 'Does the offered salary meet the minimum threshold for the specific SOC code (general threshold currently GBP 38,700 or the going rate for the occupation, whichever is higher)?', 'Salary & SOC Code Compliance', 'SELECT',
'["Yes — salary clearly exceeds both thresholds","Salary meets the general threshold but going rate needs checking","Salary relies on new entrant discount (reduced threshold)","Salary relies on tradeable points (PhD, shortage occupation)","Salary may fall below the required threshold"]',
'SKILLED_WORKER', 3, false, 'Salary thresholds vary by SOC code and whether new entrant or tradeable point reductions apply. The UKVI form captures the salary figure but does not assess whether it meets the specific threshold for that occupation code.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-04', 'Are there any concerns about the genuineness of the vacancy (e.g., role created specifically for the applicant, no genuine business need, or employer has compliance history)?', 'Salary & SOC Code Compliance', 'SELECT',
'["No concerns — established role in a reputable organisation","New role — but clear business justification exists","Small employer or startup — genuineness may be questioned","Possible concern — role may not match company''s actual needs","Employer has previous UKVI compliance issues"]',
'SKILLED_WORKER', 4, false, 'The Home Office conducts genuineness assessments. Roles at small companies, newly created positions, or employers with compliance warnings face closer scrutiny. The UKVI form captures job details but does not assess genuine vacancy risk.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-05', 'Does the employer hold a valid sponsor licence and is their HR department experienced with Skilled Worker sponsorship?', 'Employer Readiness', 'SELECT',
'["Active sponsor licence — experienced HR team","Active sponsor licence — HR unfamiliar with sponsorship duties","Sponsor licence recently granted — first time sponsoring","Sponsor licence status uncertain — needs verification","Employer is applying for a sponsor licence concurrently"]',
'SKILLED_WORKER', 5, false, 'Employers with new or poorly-managed licences risk revocation, which invalidates the application. Inexperienced HR teams may produce incorrect CoS details or miss reporting duties. The UKVI form does not assess sponsor reliability.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-06', 'If the applicant is already in the UK, what is their current visa type and are they eligible to switch to Skilled Worker?', 'Switching Eligibility', 'SELECT',
'["Not applicable — applying from outside UK","Current Skilled Worker visa — extending or changing employer","Student visa — eligible to switch","Graduate visa — eligible to switch","Visitor visa — cannot switch in-country","Other visa — switching eligibility needs checking"]',
'SKILLED_WORKER', 6, false, 'Not all visa categories permit in-country switching. Visitors and short-term visa holders must leave the UK and apply from abroad. The UKVI form captures current status but does not assess switching eligibility which affects the entire application strategy.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-07', 'Are there any complications in the applicant''s immigration history (e.g., previous visa refusals, overstays, curtailment, or removal from any country)?', 'Immigration History', 'SELECT',
'["Clean immigration history — no issues","Previous visa refusal in another country (not UK)","Previous UK visa refusal","Previous overstay or breach of conditions","Multiple immigration issues across countries"]',
'SKILLED_WORKER', 7, false, 'Skilled Worker applications are refused where applicants have adverse immigration history. The UKVI form asks about refusals (yes/no) but does not assess the severity or pattern of issues that determine case risk.');

-- =============================================
-- Visitor Questions (VIS-01 to VIS-07)
-- =============================================

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-01', 'Has the applicant previously been refused a visa to the UK or any other country?', 'Immigration Risk Profile', 'SELECT',
'["No prior refusals","Refused UK visa only","Refused visa to another country only","Refused both UK and other country visas"]',
'VISITOR_VISA', 1, false, 'Prior refusals are the strongest predictor of future refusal. The UKVI form asks yes/no but does not assess cumulative refusal pattern or cross-country refusal history which signals systemic credibility concerns.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-02', 'What ties does the applicant have to their home country that demonstrate they will return?', 'Immigration Risk Profile', 'MULTI_SELECT',
'["Stable employment (permanent contract)","Property ownership","Dependent children remaining at home","Enrolled in education","Active business ownership","None of the above"]',
'VISITOR_VISA', 2, false, 'Entry Clearance Officers assess whether the applicant is a genuine visitor who will leave after their stay. The form captures employment details but does not inventory the full range of return incentives.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-03', 'Who is funding the trip and can they provide verifiable financial evidence?', 'Financial Assessment', 'SELECT',
'["Self-funded with own bank statements available","Third-party funded (UK sponsor) with evidence available","Third-party funded (non-UK sponsor) with evidence available","Mixed funding, some evidence gaps expected"]',
'VISITOR_VISA', 3, false, 'The UKVI form asks about trip cost and who pays, but does not assess whether the funder can actually produce compliant financial evidence. Third-party funding requires additional credibility assessment.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-04', 'Is the estimated total trip cost (flights, accommodation, spending) proportionate to the applicant''s or sponsor''s income?', 'Financial Assessment', 'SELECT',
'["Yes, clearly affordable (< 20% of annual income)","Somewhat stretched (20-40% of annual income)","Disproportionately expensive (> 40% of annual income)","Unable to assess without further information"]',
'VISITOR_VISA', 4, false, 'ECOs assess financial proportionality, not just whether funds exist. A trip costing a large percentage of income raises credibility concerns that the UKVI form does not flag.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-05', 'Has the applicant previously visited the UK and complied with visa conditions?', 'Visit Credibility', 'SELECT',
'["Yes, multiple compliant visits","Yes, one compliant visit","No previous UK visits","Previous visit with overstay or breach"]',
'VISITOR_VISA', 5, false, 'A positive travel history to the UK is strong evidence of genuine visitor intent. The form captures travel dates but does not assess the compliance quality of previous visits.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-06', 'Is there any risk the visit could be perceived as having a dual intent (e.g., seeking employment, medical treatment beyond 11 months, or joining a partner)?', 'Visit Credibility', 'SELECT',
'["No dual intent risk","Low risk — visiting partner/family but clear return ties","Moderate risk — extended stay requested or sensitive purpose","High risk — circumstances suggest non-visitor intent"]',
'VISITOR_VISA', 6, false, 'Visitor visas are refused when ECOs suspect the applicant intends to stay, work, or switch visa categories. The UKVI form captures visit purpose but cannot assess the risk of perceived dual intent.');

INSERT INTO legalcase.assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-07', 'Are there any undisclosed issues that could trigger a Section 320 general grounds for refusal (e.g., use of deception, false documents, failure to disclose material facts in previous applications)?', 'Suitability Concerns', 'SELECT',
'["No suitability concerns","Possible concern — needs further investigation","Known issue — previously used incorrect information","Serious concern — deception or false documents involved"]',
'VISITOR_VISA', 7, false, 'Paragraph 320(7A) deception grounds result in 10-year re-entry bans. The form asks about character in general terms but does not probe for deception risk which requires careful lawyer assessment.');
