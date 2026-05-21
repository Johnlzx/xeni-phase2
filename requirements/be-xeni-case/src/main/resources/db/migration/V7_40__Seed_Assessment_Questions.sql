-- Seed pre-assessment questionnaire questions from docs/requirements/questionnaires/*.json
-- Sources: naturalisation.json (NAT 1-15), PartnerOutsideUK.json (POU 1-15),
--          SkilledWorker.json (SW 1-13), Visitor.json (VIS 1-13)

-- =============================================
-- Naturalisation Questions (NAT-01 to NAT-15)
-- =============================================

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-01', 'When was the applicant granted Indefinite Leave to Remain (ILR) or settled status, and is it still valid?', 'ILR Status Verification', 'SELECT',
'["ILR granted within the last 2 years — still valid","ILR granted 2-5 years ago — still valid","ILR granted more than 5 years ago — continuous residence maintained","ILR may have lapsed (absent from UK for 2+ years)","EU Settlement Scheme — settled status","Not yet granted ILR — premature application"]',
'NATURALISATION', 1, true, 'ILR lapses after 2 years continuous absence. The Form AN asks for ILR date but does not assess whether it remains valid. Lapsed ILR means the applicant must reapply for ILR before naturalising.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-02', 'Which naturalisation route applies — Section 6(1) (general) or Section 6(2) (spouse of British citizen)?', 'Qualifying Period', 'SELECT',
'["Section 6(1) — 5 years residence, 12 months since ILR","Section 6(2) — 3 years residence, married to British citizen","Unsure which section applies","May not meet either qualifying period yet"]',
'NATURALISATION', 2, true, 'Section 6(1) requires 5 years residence and 12 months ILR. Section 6(2) requires only 3 years and reduces absence thresholds. The Form AN captures dates but does not assess which statutory route applies or whether the qualifying period is met.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-03', 'What is the applicant''s total number of days absent from the UK during the qualifying period?', 'Absence Calculation', 'SELECT',
'["Under 270 days (Section 6(1)) or under 270 days (Section 6(2)) — comfortably within limits","Close to the 450-day limit (Section 6(1)) — needs precise calculation","Close to the 270-day limit (Section 6(2)) — needs precise calculation","May exceed absence limits — discretion needed","Unsure — travel records need reconstruction"]',
'NATURALISATION', 3, true, 'Section 6(1) allows max 450 days absence in 5 years; Section 6(2) allows max 270 days in 3 years. The Form AN records travel dates but does not calculate totals or assess whether limits are breached, which requires careful passport-by-passport reconstruction.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-04', 'Has the applicant been absent from the UK for more than 90 days in the 12 months immediately before the application?', 'Absence Calculation', 'SELECT',
'["No — fewer than 90 days absent in last 12 months","Close to the 90-day limit — needs precise count","Yes — exceeded 90 days but has strong discretionary grounds","Yes — significantly exceeded, may need to delay application","Unsure — need to check travel records"]',
'NATURALISATION', 4, true, 'The 90-day rule for the final 12 months is a separate requirement from the overall absence limit. Breaching it is the most common reason for naturalisation delays. The Form AN captures dates but does not flag this specific threshold.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-05', 'Has the applicant always been fully compliant with HMRC tax obligations (self-assessment filed, PAYE correct, no undeclared income)?', 'Good Character — Tax & Benefits', 'SELECT',
'["Fully compliant — all tax obligations met","Minor issue — late filing but now up to date","Outstanding tax liability or unfiled returns","Undeclared income or cash-in-hand work","Unsure — needs to check with HMRC"]',
'NATURALISATION', 5, true, 'Tax non-compliance is a good character failure ground. The Home Office cross-checks with HMRC. The Form AN asks about character generally but does not specifically probe tax compliance, which is one of the most common good character refusal reasons.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-06', 'Has the applicant received any public funds or benefits they were not entitled to, or made incorrect benefit claims?', 'Good Character — Tax & Benefits', 'SELECT',
'["No — never claimed benefits or all claims were lawful","Claimed benefits lawfully while entitled","Possible overpayment — needs checking","Received benefits while subject to NRPF condition","Benefit fraud investigation (current or past)"]',
'NATURALISATION', 6, true, 'Benefit fraud or claiming while subject to No Recourse to Public Funds is a serious good character concern. The Form AN asks about criminality but does not specifically address benefit compliance, which the Home Office actively checks.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-07', 'Are there any civil matters, family court proceedings, or non-criminal issues that could affect the good character assessment (e.g., restraining orders, civil injunctions, bankruptcy)?', 'Good Character — Undisclosed Issues', 'SELECT',
'["No civil or non-criminal issues","Family court proceedings (divorce, custody) — resolved","Family court proceedings — ongoing","Bankruptcy or IVA (Individual Voluntary Arrangement)","Civil injunction or restraining order","Multiple non-criminal issues"]',
'NATURALISATION', 7, true, 'Good character assessment extends beyond criminal convictions to civil matters, financial irresponsibility, and family court orders. The Form AN focuses on criminal declarations but non-criminal issues can still result in refusal.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-08', 'Does the applicant have any driving offences, penalty points, or fixed penalty notices (including traffic fines)?', 'Good Character — Driving & Penalties', 'SELECT',
'["No driving offences or penalties","Minor traffic penalties only (e.g., speeding fine, parking)","Driving offence resulting in court appearance","Driving ban or disqualification (current or past)","Driving without valid licence or insurance"]',
'NATURALISATION', 8, true, 'Driving offences — especially driving without insurance or while disqualified — are treated seriously in good character assessments. The Form AN asks about convictions generally, but applicants commonly forget to disclose driving penalties, which the Home Office can cross-check.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-09', 'Has the applicant passed the Life in the UK test?', 'Knowledge Requirements', 'SELECT',
'["Yes — passed and certificate available","Not yet taken — planning to book","Previously failed — needs to retake","Exempt — age 65+ or physical/mental condition","Unsure about exemption eligibility"]',
'NATURALISATION', 9, true, 'Life in the UK test is mandatory unless exempt. The Form AN asks for the certificate number but does not assess readiness or exemption eligibility. Booking delays can hold up the entire application.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-10', 'Does the applicant have the required English language evidence at CEFR B1 or above?', 'Knowledge Requirements', 'SELECT',
'["Yes — valid SELT at B1 or above","Exempt — national of majority English-speaking country","Exempt — holds UK degree or ECCTIS-confirmed qualification","Used Life in UK test as English evidence (accepted)","Does not yet have B1 evidence","Exempt — age or medical condition"]',
'NATURALISATION', 10, true, 'B1 English is required for naturalisation (higher than A1/A2 for earlier stages). The Form AN asks about English ability but does not verify the specific evidence type matches naturalisation requirements.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-11', 'Does the applicant have two suitable referees who meet the Home Office requirements (one professional, known for 3+ years, not related, British citizen)?', 'Referees', 'SELECT',
'["Yes — two suitable referees confirmed and willing","One referee confirmed — still seeking second","Referees available but may not meet all criteria","Difficulty finding referees who qualify","Unsure of referee requirements"]',
'NATURALISATION', 11, true, 'Referees must meet strict criteria (professional status, British citizen, known applicant 3+ years, not related or a lawyer). The Form AN captures referee details but does not pre-screen their suitability, leading to avoidable rejections.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-12', 'Is the applicant applying at the earliest eligible date, and has the optimal application date been calculated?', 'Timing Optimisation', 'SELECT',
'["Yes — applying at earliest eligible date","Could apply now but waiting for strategic reasons (e.g., absence calculation)","Need to calculate the exact earliest eligible date","May be applying too early — qualifying period not yet met","Delaying to resolve a good character issue first"]',
'NATURALISATION', 12, true, 'Premature applications are rejected and fees forfeited. The optimal date depends on ILR date, absence calculations, and good character timing. The Form AN does not assess whether the timing is right.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-13', 'Are there any complications in the applicant''s immigration history that could affect the naturalisation application (e.g., previous overstays, conditions breached, enforcement action)?', 'Immigration History Complications', 'SELECT',
'["Clean immigration history — no issues","Minor historical issue (e.g., brief overstay, now regularised)","Previous enforcement action (removal, deportation order)","Conditions breached during previous leave (e.g., worked without permission)","Multiple immigration issues — complex history"]',
'NATURALISATION', 13, true, 'Immigration history forms part of the good character assessment for naturalisation. The Form AN asks about previous applications but does not assess the severity of historical issues or whether they constitute a good character bar.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-14', 'Does the applicant have all original passports (current and expired) covering the qualifying period, or a satisfactory explanation for any missing ones?', 'Document Readiness', 'SELECT',
'["All passports available (current and expired)","Current passport available, most expired passports available","Some passports missing — can provide travel records from airline/border records","Significant gaps in passport documentation","Passport from qualifying period was from a country that does not reissue records"]',
'NATURALISATION', 14, true, 'Original passports are needed to verify travel history and absence calculations. Missing passports require alternative evidence (e.g., SAR from Home Office). The Form AN assumes documents are available but passport gaps are a common issue for naturalisation applicants.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('NAT-15', 'Has the applicant obtained (or can they obtain) a Subject Access Request (SAR) from the Home Office to verify their immigration records?', 'Document Readiness', 'SELECT',
'["Not needed — all records clear and documented","Already obtained SAR — records consistent","SAR submitted — awaiting response","Considering SAR — may have discrepancies to check","Not aware of SAR option"]',
'NATURALISATION', 15, false, 'SARs reveal what the Home Office holds on file, including any adverse records the applicant may not be aware of. Submitting a SAR before naturalisation can identify issues that would otherwise cause refusal. The Form AN does not suggest this proactive step.');

-- =============================================
-- Partner Outside UK Questions (POU-01 to POU-15)
-- =============================================

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-01', 'How and when did the UK sponsor obtain their settled status (British citizenship, ILR, or EU settled status)?', 'Sponsor Immigration Status', 'SELECT',
'["British citizen by birth","Naturalised British citizen","ILR holder — granted within the last 2 years","ILR holder — granted more than 2 years ago","EU Settlement Scheme — settled status","Unsure of sponsor''s exact immigration history"]',
'PARTNER_OUTSIDE_UK_VISA', 1, true, 'The UKVI form asks if the sponsor is ''settled'' but not the route or timing. A recently-granted ILR via a different partner raises serial sponsorship concerns. Naturalisation date affects Section 6(2) eligibility for the applicant''s future citizenship.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-02', 'Has the sponsor previously sponsored another partner for a UK visa?', 'Sponsor Immigration Status', 'SELECT',
'["No — first time sponsoring a partner","Yes — sponsored a previous partner (now divorced/separated)","Yes — sponsored a previous partner who was refused","Unsure"]',
'PARTNER_OUTSIDE_UK_VISA', 2, true, 'Serial sponsorship is a red flag for ECOs. While not an automatic bar, it triggers closer scrutiny of the genuine relationship. The UKVI form does not ask about the sponsor''s sponsorship history.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-03', 'What types of evidence can the couple provide to demonstrate a genuine and subsisting relationship?', 'Genuine Relationship Evidence', 'MULTI_SELECT',
'["Photographs together across different occasions","Communication evidence (messages, call logs, video call history)","Evidence of visits to each other''s countries","Joint financial commitments (transfers, shared expenses)","Correspondence from third parties acknowledging the relationship","Marriage/civil partnership certificate","Evidence of cohabitation (if applicable)"]',
'PARTNER_OUTSIDE_UK_VISA', 3, true, 'The UKVI form captures relationship dates but not the evidence inventory. The quality and variety of evidence directly affects refusal risk, particularly for relationships formed online or across distances.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-04', 'How did the couple meet and how have they maintained the relationship?', 'Genuine Relationship Evidence', 'SELECT',
'["Met in person, regular physical visits since","Met in person, maintained primarily online due to distance","Met online, have met in person multiple times","Met online, met in person once or not yet","Arranged marriage — families introduced the couple"]',
'PARTNER_OUTSIDE_UK_VISA', 4, true, 'The manner of meeting affects the evidence strategy. Online-only relationships face higher scrutiny. Arranged marriages require different evidence (family involvement, cultural context). The UKVI form does not capture relationship formation context.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-05', 'Which financial category will be relied upon to meet the minimum income requirement (currently GBP 29,000)?', 'Financial Requirement', 'SELECT',
'["Category A — Sponsor''s salaried employment (6+ months with same employer)","Category B — Sponsor''s salaried employment (variable income, 12-month average)","Category C — Non-employment income (pension, rental, dividends)","Category D — Cash savings (GBP 62,500+ above any threshold shortfall)","Category F — Self-employment income","Combination of categories"]',
'PARTNER_OUTSIDE_UK_VISA', 5, true, 'Each financial category has different evidence requirements and compliance risks. The UKVI form collects income figures but does not assess which category applies or whether evidence will meet the specific category rules.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-06', 'Are there any complications with the sponsor''s financial evidence (e.g., recent job change, self-employment, cash-in-hand work, overseas income)?', 'Financial Requirement', 'SELECT',
'["No complications — straightforward salaried employment","Recent job change (within last 6 months)","Self-employed with complex accounts","Multiple income sources or overseas income","Cash-in-hand or informal employment","Currently unemployed — relying on savings or other income"]',
'PARTNER_OUTSIDE_UK_VISA', 6, true, 'Financial complications are the leading cause of partner visa refusals. The UKVI form captures income amounts but not the complexity factors that determine whether evidence will be ECO-compliant.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-07', 'Does the applicant have the required English language evidence (CEFR A1 for entry clearance)?', 'English Language', 'SELECT',
'["SELT test passed (approved provider)","Exempt — national of majority English-speaking country","Exempt — academic qualification taught in English (with ECCTIS confirmation)","Not yet taken the test","Previously failed the test"]',
'PARTNER_OUTSIDE_UK_VISA', 7, true, 'The UKVI form asks about English ability but not the readiness status of evidence. Missing or invalid English language evidence is a common and easily avoidable refusal ground.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-08', 'Is the proposed UK accommodation adequate and available without making anyone else homeless?', 'Accommodation', 'SELECT',
'["Own property with sufficient space","Rented property — landlord consent obtained","Rented property — landlord consent not yet obtained","Living with family — may be overcrowded","No accommodation arranged yet"]',
'PARTNER_OUTSIDE_UK_VISA', 8, true, 'Adequate accommodation is a mandatory requirement. The UKVI form captures the address but not whether it meets the ''adequate and not overcrowded'' threshold or whether third-party consent is in place.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-09', 'Are there any undisclosed issues that could trigger refusal on suitability grounds (e.g., previous use of deception, false documents, undisclosed relationships, or failure to disclose material facts)?', 'Suitability / Para 322(5)', 'SELECT',
'["No suitability concerns","Possible concern — inconsistency in previous applications","Known issue — previously used incorrect information","Serious concern — deception or false documents involved"]',
'PARTNER_OUTSIDE_UK_VISA', 9, true, 'Paragraph 322(5) deception grounds and Section S-EC.2.2 suitability criteria can result in mandatory refusal and re-entry bans. The form asks general character questions but does not probe for the specific deception risks that lawyers must assess.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-10', 'Has the applicant or sponsor previously been involved in a sham marriage or civil partnership, or is there a significant age gap, language barrier, or other factor that may raise genuineness concerns?', 'Suitability / Para 322(5)', 'SELECT',
'["No concerns — relationship is straightforward","Significant age gap but genuine relationship","Language barrier between the couple","Short relationship duration before marriage/application","Multiple risk factors present"]',
'PARTNER_OUTSIDE_UK_VISA', 10, true, 'ECOs assess relationships for genuineness indicators beyond what the form captures. Age gaps, language barriers, and short courtship periods are not automatic bars but require proactive evidence to address concerns.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-11', 'Are there dependant children included in this application, and if so, are there any custody or consent issues?', 'Dependants', 'SELECT',
'["No dependant children","Dependant children included — no custody issues","Dependant children included — sole custody obtained","Dependant children included — consent from other parent required","Dependant children included — custody dispute ongoing"]',
'PARTNER_OUTSIDE_UK_VISA', 11, true, 'Dependant children with custody complications can delay or prevent applications. The UKVI form asks for child details but does not assess consent or custody risk which affects case strategy.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-12', 'Is the applicant from a country requiring a TB test, and has the test been completed?', 'TB Test & Medical', 'SELECT',
'["Not required — applicant''s country is not on the TB list","Required and completed — valid certificate available","Required but not yet done — approved clinic accessible","Required but not yet done — no approved clinic nearby"]',
'PARTNER_OUTSIDE_UK_VISA', 12, true, 'TB test certificates are mandatory for listed countries and expire after 6 months. The UKVI form asks about TB status but does not assess logistical readiness, which can delay applications significantly.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-13', 'Is there a time-sensitive factor driving this application (e.g., pregnancy, children starting school, sponsor''s health, visa expiry in current country)?', 'Case Urgency', 'SELECT',
'["No time pressure","Moderate urgency — preferred timeline within 3-6 months","High urgency — pregnancy, school year, or health issue","Critical — visa expiry in current country or safety concern"]',
'PARTNER_OUTSIDE_UK_VISA', 13, false, 'Urgency determines whether to apply for priority processing and affects the document preparation timeline. The UKVI form captures intended travel dates but not the underlying urgency drivers.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-14', 'Is the UK sponsor responsive and able to provide documents promptly (bank statements, employer letters, accommodation evidence)?', 'Third-Party Cooperation', 'SELECT',
'["Fully cooperative — responds promptly and has documents ready","Cooperative but slow — needs reminders and support","Partially cooperative — reluctant to share financial details","Uncooperative — difficult to obtain sponsor evidence"]',
'PARTNER_OUTSIDE_UK_VISA', 14, true, 'Sponsor cooperation is the most common bottleneck in partner visa cases. The UKVI form assumes sponsor evidence is available; in practice, uncooperative sponsors can derail applications.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('POU-15', 'Has the applicant previously instructed another immigration adviser for this or a related application?', 'Case Complexity', 'SELECT',
'["No previous legal representation","Yes — same adviser for a different visa type","Yes — different adviser, switching due to dissatisfaction","Yes — different adviser, previous application refused"]',
'PARTNER_OUTSIDE_UK_VISA', 15, false, 'Applicants switching advisers after refusal may have complex histories or undisclosed issues. Previous adviser involvement also indicates whether earlier applications created precedent (good or bad) that affects the current case.');

-- =============================================
-- Skilled Worker Questions (SW-01 to SW-13)
-- =============================================

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-01', 'What is the current status of the Certificate of Sponsorship (CoS)?', 'Certificate of Sponsorship', 'SELECT',
'["Defined CoS assigned — ready to use","Undefined CoS assigned — ready to use","CoS requested but not yet assigned by employer","Employer has not yet started the CoS process","Previous CoS expired or cancelled"]',
'SKILLED_WORKER', 1, true, 'Applications cannot proceed without a valid CoS. Defined CoS (for entry clearance) requires Home Office allocation; undefined CoS (for in-UK switching) is assigned directly. The UKVI form asks for the CoS reference but not its current status or readiness.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-02', 'Is the information on the CoS accurate and consistent with the applicant''s actual role, salary, and qualifications?', 'Certificate of Sponsorship', 'SELECT',
'["Yes — all CoS details verified and accurate","Minor discrepancies — job title or SOC code may need checking","Salary on CoS may not match actual offer or payslips","Unsure — have not reviewed the CoS details yet"]',
'SKILLED_WORKER', 2, true, 'CoS errors are a common refusal ground and cannot be corrected after submission. Discrepancies between the CoS and supporting evidence trigger credibility concerns. The UKVI form accepts the CoS reference but does not verify consistency.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-03', 'Does the offered salary meet the minimum threshold for the specific SOC code (general threshold currently GBP 38,700 or the going rate for the occupation, whichever is higher)?', 'Salary & SOC Code Compliance', 'SELECT',
'["Yes — salary clearly exceeds both thresholds","Salary meets the general threshold but going rate needs checking","Salary relies on new entrant discount (reduced threshold)","Salary relies on tradeable points (PhD, shortage occupation)","Salary may fall below the required threshold"]',
'SKILLED_WORKER', 3, true, 'Salary thresholds vary by SOC code and whether new entrant or tradeable point reductions apply. The UKVI form captures the salary figure but does not assess whether it meets the specific threshold for that occupation code.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-04', 'Are there any concerns about the genuineness of the vacancy (e.g., role created specifically for the applicant, no genuine business need, or employer has compliance history)?', 'Salary & SOC Code Compliance', 'SELECT',
'["No concerns — established role in a reputable organisation","New role — but clear business justification exists","Small employer or startup — genuineness may be questioned","Possible concern — role may not match company''s actual needs","Employer has previous UKVI compliance issues"]',
'SKILLED_WORKER', 4, true, 'The Home Office conducts genuineness assessments. Roles at small companies, newly created positions, or employers with compliance warnings face closer scrutiny. The UKVI form captures job details but does not assess genuine vacancy risk.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-05', 'Does the employer hold a valid sponsor licence and is their HR department experienced with Skilled Worker sponsorship?', 'Employer Readiness', 'SELECT',
'["Active sponsor licence — experienced HR team","Active sponsor licence — HR unfamiliar with sponsorship duties","Sponsor licence recently granted — first time sponsoring","Sponsor licence status uncertain — needs verification","Employer is applying for a sponsor licence concurrently"]',
'SKILLED_WORKER', 5, true, 'Employers with new or poorly-managed licences risk revocation, which invalidates the application. Inexperienced HR teams may produce incorrect CoS details or miss reporting duties. The UKVI form does not assess sponsor reliability.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-06', 'If the applicant is already in the UK, what is their current visa type and are they eligible to switch to Skilled Worker?', 'Switching Eligibility', 'SELECT',
'["Not applicable — applying from outside UK","Current Skilled Worker visa — extending or changing employer","Student visa — eligible to switch","Graduate visa — eligible to switch","Visitor visa — cannot switch in-country","Other visa — switching eligibility needs checking"]',
'SKILLED_WORKER', 6, true, 'Not all visa categories permit in-country switching. Visitors and short-term visa holders must leave the UK and apply from abroad. The UKVI form captures current status but does not assess switching eligibility which affects the entire application strategy.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-07', 'Can the applicant demonstrate GBP 1,270 in personal savings held for 28 consecutive days (if not exempt via A-rated sponsor)?', 'Maintenance Requirement', 'SELECT',
'["Exempt — sponsor is A-rated and confirming maintenance on CoS","Yes — funds available and held for 28+ days","Funds available but 28-day requirement not yet met","May not meet the maintenance requirement","Unsure of sponsor''s rating or maintenance arrangement"]',
'SKILLED_WORKER', 7, true, 'A-rated sponsors can certify maintenance on the CoS, removing the need for personal savings evidence. If not exempt, the 28-day holding requirement is strict. The UKVI form asks about finances but not maintenance route awareness.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-08', 'Does the applicant''s role or research area require Academic Technology Approval Scheme (ATAS) clearance?', 'ATAS Clearance', 'SELECT',
'["Not required — role is not in a sensitive research area","Required and already obtained","Required but not yet applied","Unsure — needs checking against ATAS list"]',
'SKILLED_WORKER', 8, true, 'ATAS clearance is mandatory for certain research-related roles and can take 4-6 weeks. Missing ATAS blocks the application entirely. The UKVI form asks for ATAS certificate number but does not assess whether it is required or obtainable in time.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-09', 'Are there dependants (partner/children) applying concurrently, and do they have any complications (e.g., own immigration issues, custody disputes)?', 'Dependants', 'SELECT',
'["No dependants","Dependants applying — no complications","Dependants applying — partner has own immigration history issues","Dependants applying — child custody or consent issues","Dependants will apply separately at a later date"]',
'SKILLED_WORKER', 9, true, 'Dependant applications add financial requirements (additional maintenance funds) and evidential complexity. The UKVI form captures dependant details but not whether their circumstances create complications for the main application.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-10', 'Is the applicant planning to settle in the UK long-term, and how does this application fit into their ILR timeline?', 'ILR Trajectory', 'SELECT',
'["Yes — on track for ILR (5 years continuous Skilled Worker)","Yes — but this is a new role/employer, ILR clock may be affected","Unsure — may leave UK before ILR eligibility","No — temporary assignment, will return home","Not applicable — first Skilled Worker application"]',
'SKILLED_WORKER', 10, false, 'ILR requires 5 years continuous leave and meeting salary thresholds at the time of settlement. Changing employers or roles can affect the timeline. The UKVI form captures the current application but not the long-term settlement strategy.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-11', 'Are there any complications in the applicant''s immigration history (e.g., previous visa refusals, overstays, curtailment, or removal from any country)?', 'Immigration History', 'SELECT',
'["Clean immigration history — no issues","Previous visa refusal in another country (not UK)","Previous UK visa refusal","Previous overstay or breach of conditions","Multiple immigration issues across countries"]',
'SKILLED_WORKER', 11, true, 'Skilled Worker applications are refused where applicants have adverse immigration history. The UKVI form asks about refusals (yes/no) but does not assess the severity or pattern of issues that determine case risk.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-12', 'Are all required documents available and in order (passport, qualifications, English language evidence, TB certificate if applicable)?', 'Document Readiness', 'SELECT',
'["All documents available and valid","Most documents available — one or two items pending","Qualification equivalency needs ECCTIS assessment","TB certificate needed but not yet obtained","Multiple documents missing or need translation"]',
'SKILLED_WORKER', 12, true, 'Missing documents cause delays and potential refusals. ECCTIS qualification assessments take 10-15 working days. The UKVI form assumes documents exist but does not assess readiness or procurement timelines.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('SW-13', 'Is there an employer-imposed start date or other deadline driving the application timeline?', 'Case Logistics', 'SELECT',
'["No fixed deadline — flexible start date","Preferred start date within 2-3 months","Employer requires start within 1 month","Urgent — offer at risk if not processed quickly","Current visa expiring soon — must switch before expiry"]',
'SKILLED_WORKER', 13, true, 'Employer deadlines and visa expiry dates determine whether standard or priority processing is needed. The UKVI form captures intended dates but not the business consequences of delays.');

-- =============================================
-- Visitor Questions (VIS-01 to VIS-13)
-- =============================================

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-01', 'Has the applicant previously been refused a visa to the UK or any other country?', 'Immigration Risk Profile', 'SELECT',
'["No prior refusals","Refused UK visa only","Refused visa to another country only","Refused both UK and other country visas"]',
'VISITOR_VISA', 1, true, 'Prior refusals are the strongest predictor of future refusal. The UKVI form asks yes/no but does not assess cumulative refusal pattern or cross-country refusal history which signals systemic credibility concerns.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-02', 'What is the applicant''s current immigration status in their country of residence?', 'Immigration Risk Profile', 'SELECT',
'["Citizen/national of country of residence","Permanent resident","Temporary visa holder (work/study)","Undocumented or irregular status"]',
'VISITOR_VISA', 2, true, 'Applicants without secure status in their home country present higher immigration risk. The UKVI form captures current nationality but not the quality of ties to the country of residence.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-03', 'What ties does the applicant have to their home country that demonstrate they will return?', 'Immigration Risk Profile', 'MULTI_SELECT',
'["Stable employment (permanent contract)","Property ownership","Dependent children remaining at home","Enrolled in education","Active business ownership","None of the above"]',
'VISITOR_VISA', 3, true, 'Entry Clearance Officers assess whether the applicant is a genuine visitor who will leave after their stay. The form captures employment details but does not inventory the full range of return incentives.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-04', 'Who is funding the trip and can they provide verifiable financial evidence?', 'Financial Assessment', 'SELECT',
'["Self-funded with own bank statements available","Third-party funded (UK sponsor) with evidence available","Third-party funded (non-UK sponsor) with evidence available","Mixed funding, some evidence gaps expected"]',
'VISITOR_VISA', 4, true, 'The UKVI form asks about trip cost and who pays, but does not assess whether the funder can actually produce compliant financial evidence. Third-party funding requires additional credibility assessment.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-05', 'Is the estimated total trip cost (flights, accommodation, spending) proportionate to the applicant''s or sponsor''s income?', 'Financial Assessment', 'SELECT',
'["Yes, clearly affordable (< 20% of annual income)","Somewhat stretched (20-40% of annual income)","Disproportionately expensive (> 40% of annual income)","Unable to assess without further information"]',
'VISITOR_VISA', 5, true, 'ECOs assess financial proportionality, not just whether funds exist. A trip costing a large percentage of income raises credibility concerns that the UKVI form does not flag.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-06', 'Has the applicant previously visited the UK and complied with visa conditions?', 'Visit Credibility', 'SELECT',
'["Yes, multiple compliant visits","Yes, one compliant visit","No previous UK visits","Previous visit with overstay or breach"]',
'VISITOR_VISA', 6, true, 'A positive travel history to the UK is strong evidence of genuine visitor intent. The form captures travel dates but does not assess the compliance quality of previous visits.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-07', 'Is there any risk the visit could be perceived as having a dual intent (e.g., seeking employment, medical treatment beyond 11 months, or joining a partner)?', 'Visit Credibility', 'SELECT',
'["No dual intent risk","Low risk — visiting partner/family but clear return ties","Moderate risk — extended stay requested or sensitive purpose","High risk — circumstances suggest non-visitor intent"]',
'VISITOR_VISA', 7, true, 'Visitor visas are refused when ECOs suspect the applicant intends to stay, work, or switch visa categories. The UKVI form captures visit purpose but cannot assess the risk of perceived dual intent.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-08', 'Can the applicant provide bank statements from a recognised institution covering the last 6 months?', 'Document Readiness', 'SELECT',
'["Yes, formal bank statements readily available","Yes, but from mobile money or informal banking only","Partially — some months missing or account recently opened","No — financial evidence will be difficult to obtain"]',
'VISITOR_VISA', 8, true, 'The UKVI form assumes financial documents exist. In practice, applicants from certain countries use cash-based economies or mobile money, which may not produce ECO-acceptable statements.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-09', 'Are all supporting documents available in English or can certified translations be arranged?', 'Document Readiness', 'SELECT',
'["All documents already in English","Translations needed but can be arranged","Some documents cannot be easily translated","Unsure about translation requirements"]',
'VISITOR_VISA', 9, true, 'Non-English documents without certified translations are commonly rejected or given reduced weight. The UKVI form does not assess document language readiness.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-10', 'Is the applicant''s nationality considered high-risk for visitor visa refusals (based on Home Office refusal rate data)?', 'Nationality-Specific Risk', 'SELECT',
'["Low-risk nationality (< 10% refusal rate)","Medium-risk nationality (10-30% refusal rate)","High-risk nationality (> 30% refusal rate)","Unsure — need to check refusal rate statistics"]',
'VISITOR_VISA', 10, true, 'Refusal rates vary dramatically by nationality. High-risk nationalities require stronger evidence bundles. This is a case strategy consideration that does not appear in the UKVI form.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-11', 'Are there any undisclosed issues that could trigger a Section 320 general grounds for refusal (e.g., use of deception, false documents, failure to disclose material facts in previous applications)?', 'Suitability Concerns', 'SELECT',
'["No suitability concerns","Possible concern — needs further investigation","Known issue — previously used incorrect information","Serious concern — deception or false documents involved"]',
'VISITOR_VISA', 11, true, 'Paragraph 320(7A) deception grounds result in 10-year re-entry bans. The form asks about character in general terms but does not probe for deception risk which requires careful lawyer assessment.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-12', 'Is there a time-sensitive reason for this visit (e.g., family event, medical appointment, business meeting with fixed date)?', 'Case Logistics', 'SELECT',
'["No time pressure","Preferred travel date within 4-6 weeks","Fixed event date within 2-4 weeks","Urgent — less than 2 weeks to event/travel"]',
'VISITOR_VISA', 12, true, 'Case urgency determines whether standard or priority processing is needed and affects document preparation strategy. The UKVI form captures intended travel dates but not the urgency context.');

INSERT INTO assessment_questions (question_id, question_text, category, answer_type, answer_options, visa_type, display_order, is_required, rationale)
VALUES ('VIS-13', 'Has the applicant previously instructed another immigration adviser for a UK visa application?', 'Prior Legal Advice', 'SELECT',
'["No previous legal representation","Yes, same adviser for a successful application","Yes, different adviser — switching due to dissatisfaction","Yes, different adviser — previous application refused"]',
'VISITOR_VISA', 13, false, 'Applicants switching advisers after refusal or mid-case may indicate complex history or unrealistic expectations. This context is not captured in the UKVI form but is essential for case risk assessment.');
