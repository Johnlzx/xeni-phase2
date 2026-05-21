

Entity & Relationship Objects

  
  

## Entity Objects

  

### 1) Person

What it is:  
A Person represents a real-world individual who interacts with the firm or appears in immigration casework. This includes applicants, dependants, employer contacts, referees, introducers, and other individuals connected to matters or organisations.

A Person is a persistent identity object that exists independently of any specific matter, application, or organisation.

Why it exists:  
The Person object provides a single canonical identity record for an individual across the entire system. This allows the firm to maintain a consistent view of an individual’s information and history, even when they appear in multiple matters or interact with the firm in different roles.

Without a Person entity, information about the same individual would become fragmented across multiple cases, preventing reliable automation, auditability, and client lifecycle tracking.

The Person entity therefore supports both:

- CRM functions (leads, contacts, relationships)
    
- Case management functions (applicants, dependants, sponsors, referees)
    

  

---

### 2) Organisation

What it is:  
An Organisation represents a real-world legal entity, institution, or structured group that participates in immigration matters or interacts with the firm. Examples include employers, sponsors, universities, recruitment agencies, landlords, or client companies.

The Organisation object represents the institutional identity of an entity rather than the individuals who work within it.

Why it exists:  
Many immigration matters involve organisations that play a formal or regulatory role, such as sponsoring an employee, providing education, or acting as a legal or commercial partner. The Organisation entity provides a single canonical record for these institutions across all matters and applications.

This allows the system to maintain consistent organisational information, manage regulatory attributes (such as sponsor licences), and track relationships with the firm and with individuals across multiple engagements.

The Organisation entity supports both:

- CRM functions (client companies, referrers, partner organisations)
    
- Casework functions (employers, sponsors, educational institutions)
    

---

  

### 3) Matter (Case)

What it is:  
A Matter represents the primary unit of legal work and engagement between the firm and a client. It acts as the operational container within which immigration work is organised and delivered.

A Matter may involve one or more immigration applications, legal advice, administrative reviews, appeals, or other related legal activities. It represents the overall case engagement rather than any single filing event.

---

Why it exists:  
The Matter object establishes the operational boundary for legal work within the system. It groups together all relevant participants, information, tasks, documents, and filings associated with a specific legal engagement.

By structuring work around matters, the system can manage:

- client relationships
    
- regulatory obligations
    
- billing arrangements
    
- deadlines and service delivery
    
- documentation and communications  
      
    

The Matter therefore serves as the central coordination point for both CRM and case management activity.

---

  

### 4) Application

What it is:  
An Application represents a specific immigration filing or procedural submission made to a government authority within the context of a Matter. Examples include an initial visa application, an extension, an administrative review, an appeal, or a re-submission following a refusal.

An Application captures the exact filing event, including the forms used, the information submitted, the supporting evidence bundle, and the resulting decision.

  

Why it exists:  
Immigration matters frequently involve multiple filings over time, each with its own submission details, evidence, forms, and outcomes. The Application object provides the correct boundary for capturing what was filed, when it was filed, by whom, and with what information.

Without an Application entity, it would be difficult to accurately represent:

- the history of submissions
    
- the evidence used for each submission
    
- the form versions completed
    
- the parties included in each filing
    
- the decisions issued by authorities  
      
    

The Application therefore acts as the procedural record of a specific immigration submission.

---

  

### 5) Evidence

What it is:  
Evidence represents a concrete artefact that provides information relevant to immigration casework. This can include documents, images, structured files, communications, or external data responses that support claims made within an application.

Evidence is the primary source material from which facts are derived, validated, and referenced in immigration filings.

Examples of evidence include:

- passport scans
    
- degree certificates
    
- employment contracts
    
- bank statements
    
- marriage certificates
    
- screenshots
    
- emails
    
- government notices
    
- transcripts
    
- API responses from external systems  
      
    

Evidence objects represent the original artefact itself, rather than the information extracted from it.

  

Why it exists:  
Immigration applications rely heavily on documentary proof. Evidence objects provide a structured way to store and manage these artefacts while ensuring that the system maintains a clear and auditable connection between:

- documents
    
- extracted facts
    
- application submissions
    
- regulatory requirements  
      
    

Evidence therefore forms the foundation of factual verification and auditability within the system. It allows both humans and automated agents to trace any asserted fact back to the underlying source material.

---

  

### 6) Fact

What it is:  
A Fact represents a normalized statement about the world that is relevant to immigration casework. It captures a specific piece of structured information about a person, organisation, matter, or application that may be required for decision-making, document preparation, or regulatory compliance.

A Fact is not the document or source itself, but rather the structured claim derived from evidence or provided by a participant.

Examples of facts include:

- A person’s passport number
    
- A person’s date of birth
    
- An employment start date
    
- A sponsor licence number
    
- A salary amount
    
- A marital status  
      
    

Facts provide the structured data layer that allows immigration applications, requirements, and automation processes to operate reliably.

  

Why it exists:  
Immigration processes require many pieces of structured information that must be reused across forms, documents, and filings. The Fact entity acts as the system’s working memory, storing the information that the firm believes to be true about a subject at a given time.

By separating facts from documents and applications, the system can:

- reuse information across multiple matters and applications
    
- update information as circumstances change
    
- map structured data directly to visa forms
    
- enable automated reasoning and validation by agents  
      
    

Facts therefore represent the core knowledge layer of the system.

NOTE: Immigration facts have "expiry dates" (e.g., Passport expiry, English test validity). Add ValidFrom and ValidTo attributes to the Fact or AssertedFact object.

---

  
  

### 7) Fact Type

What it is:  
A Fact Type is the schema definition for a category of facts. It defines what a fact means, what kind of value it can hold, and how it should be validated, displayed, and extracted.

Examples:

- Passport Number
    
- Date of Birth
    
- Employment Start Date
    
- Salary Amount
    
- Has Criminal Convictions (Yes/No)
    
- Sponsor Licence Number
    

A Fact Type is not case-specific. It is a shared system-level definition used to create consistent Fact instances.

  

Why it exists:  
Immigration work depends on collecting the same categories of information repeatedly across matters, applications, forms, and requirements. Fact Type exists to enforce consistency and determinism:

- consistent naming and semantics (“passport number” means the same thing everywhere)
    
- consistent validation (format, allowed values, required/optional)
    
- consistent queryability (reporting, completeness checks, eligibility logic)
    
- consistent automation (agents know what to extract and how to interpret it)  
      
    

Without Fact Types, facts become free-text and agents cannot reliably map evidence → facts → form fields → requirements.

### 

---

  
  
8) Requirement Template  
  

What it is:  
A Requirement Template is a reusable definition of the information, evidence, and conditions that must be satisfied for a specific immigration route, application type, or procedural stage.

It represents the codification of immigration policy and internal legal process into a structured set of requirements that the system can apply automatically to matters and applications.

A Requirement Template groups together a set of Requirement Definitions that apply to a particular route or workflow.

Examples include:

- Skilled Worker – Evidence Requirements
    
- Spouse Visa – Financial Requirement Checks
    
- ILR – Residence and Absence Requirements
    
- Sponsor Licence – Supporting Documentation  
      
    

A Requirement Template does not represent work being done on a specific case. Instead, it defines which requirements apply to a category of cases.

Why it exists:  
Immigration applications are governed by complex rules requiring specific information and supporting evidence. Requirement Templates translate these regulatory and procedural requirements into structured operational workflows that the system can apply consistently.

Rather than embedding rule logic directly, templates assemble the relevant Requirement Definitions for a particular route or stage.

By defining reusable templates, the system can:

- standardise case preparation across matters
    
- automatically generate case checklists
    
- ensure regulatory requirements are consistently enforced
    
- enable agents to evaluate application completeness and eligibility  
      
    

Requirement Templates therefore act as the bridge between legal policy and operational execution, organising the relevant requirements for a specific immigration pathway.

  

---

  

### 9) Requirement Definition

What it is:  
A Requirement Definition represents a single legal or procedural requirement that must be satisfied within an immigration process. It defines the rule itself — the specific condition, information, or evidence that must be provided or verified.

Examples include:

- Proof of English Language Ability
    
- Passport Copy Required
    
- Salary Meets Skilled Worker Threshold
    
- Evidence of Relationship (Spouse Visa)
    
- Continuous Residence Requirement (ILR)  
      
    

A Requirement Definition represents the canonical definition of a requirement, independent of any particular visa route or case.

Why it exists:  
Many immigration requirements appear repeatedly across different visa routes and application types. A Requirement Definition allows these rules to be defined once and reused consistently across multiple Requirement Templates.

By separating the rule itself from the template that uses it, the system can:

- reuse common legal requirements across different visa routes
    
- ensure consistent interpretation of requirements
    
- maintain a single definition when immigration rules change
    
- allow agents to reason about requirements across all cases  
      
    

Requirement Definitions therefore represent the atomic rule layer of the system, while Requirement Templates organise these rules into route-specific requirement sets.

---

  

### 10) Visa Form Schema

What it is:  
A Visa Form Schema represents the structured definition of a specific government application form used in immigration processes. It describes the form’s structure, including its sections, fields, validation rules, and logical dependencies.

The schema models the machine-readable representation of a filing form, allowing the system to understand what information is required for a submission and how that information should be structured.

Examples include:

- Skilled Worker Visa Application Form
    
- Student Visa Application Form
    
- Spouse Visa Application Form
    
- Administrative Review Request Form  
      
    

Each schema corresponds to a specific form version issued by the Home Office or another immigration authority.

Why it exists:  
Government application forms require structured information to be provided in a precise format. The Visa Form Schema allows the system to represent these forms programmatically so that information stored in the system can be mapped directly to form fields.

By defining forms as schemas, the system can:

- automatically populate forms using stored facts
    
- validate that required information is present before submission
    
- detect missing or inconsistent data
    
- guide agents and users through form completion  
      
    

The Visa Form Schema therefore acts as the interface between the system’s internal data model and external government submission formats.

---

  

### 11) User 

What it is:  
A User represents an authenticated member of the firm or an authorised system principal that interacts with the platform. Users include advisors, lawyers, paralegals, caseworkers, administrative staff, and other internal personnel responsible for managing matters and applications.

A User represents the human actor within the system responsible for operational actions and decisions.

System automation or agents may also act under controlled identities associated with the system, but the User entity specifically represents internal firm actors with permissions and accountability.

Why it exists:  
Immigration casework involves multiple participants performing specialised roles within a regulated environment. The User entity exists to ensure that all actions taken within the system can be attributed to an identifiable actor.

By representing internal users explicitly, the system can support:

- accountability for decisions and actions
    
- assignment of casework responsibilities
    
- access control to sensitive data
    
- compliance with audit and regulatory requirements
    

The User entity therefore forms the identity and responsibility layer for internal system activity.

---

  

### 12) Communication

What it is:  
A Communication is a first-class record of an interaction relevant to firm operations and casework. It represents a single message or interaction event across supported channels such as:

- Email
    
- WhatsApp / SMS
    
- Client portal message
    
- Phone call (with notes or transcript)
    
- Meeting (with minutes/transcript)
    
- Internal note (where treated as part of the case record)  
      
    

A Communication captures the content and metadata of the interaction (who, when, how, what was said), independent of where it is later linked (Matter/Application) and independent of any attachments (which should be stored as Evidence).

  

Why it exists:  
Communications are a primary driver of immigration case progress: clients provide information, confirm details, send documents, receive advice, and respond to requests. In an agentic system, Communications are also a key source of candidate facts, task triggers, and audit trails.

A Communication entity allows the system to:

- centralise interactions into the SSOT alongside facts, evidence, and checklists
    
- enable agents to extract candidate facts and create AssertedFacts with traceable provenance
    
- support workflow management (waiting on client, follow-ups, escalation)
    
- provide a defensible audit record of what was requested, provided, advised, and confirmed
    

Without a Communication object, interactions remain fragmented across inboxes and messaging apps, making automation brittle and undermining traceability.

---

### 13) CommunicationThread

What it is:  
A CommunicationThread represents a conversation container that groups related Communication records into a single ongoing exchange.

A thread corresponds to a continuous conversation across one channel or context, such as:

- an email thread (messages linked by Message-ID / In-Reply-To)
    
- a WhatsApp chat with a client
    
- an SMS conversation
    
- a client portal message thread
    
- an internal discussion thread
    

Each Communication represents an individual message or event within that thread.

CommunicationThread therefore represents the conversation itself, while Communication represents individual messages within the conversation.

Why it exists:  
In real-world communication, conversations occur as sequences of messages rather than isolated events. Linking messages to matters or applications is significantly easier and more stable when done at the thread level, rather than per message.

CommunicationThread allows the system to:

- group related messages into a single conversational context
    
- anchor the conversation to a Matter or Application once, rather than repeatedly per message
    
- preserve the chronological structure of interactions
    
- simplify automation and routing of communications
    
- provide a clearer audit trail of client conversations  
      
    

This helps reduce ambiguity when linking communications to casework.

  

---

## Relationship Objects

  

### 1) MatterParty

What it is:  
MatterParty is a relationship object that connects a Matter to a Person or Organisation, defining the role that entity plays within that specific matter.

It represents the participation of an individual or organisation in a case engagement.

Examples include:

- Applicant
    
- Dependant
    
- Sponsor
    
- Employer
    
- Referrer
    
- Legal Representative
    
- Interpreter
    
- Employer Contact  
      
    

A MatterParty record therefore represents “this person or organisation participates in this matter in this role.”

  

Why it exists:  
People and organisations may participate in many matters over time, often in different roles. The MatterParty relationship allows the system to represent these contextual roles without embedding them in the Person or Organisation entities.

For example, the same person may be:

- an applicant in one matter
    
- a dependant in another matter
    
- a sponsor contact in a third matter
    

By separating identity from role, the system can maintain a consistent record of individuals and organisations while allowing their participation in matters to vary.

MatterParty therefore provides the contextual relationship layer between entities and case engagements.

---

  

### 2) ApplicationParty

What it is:  
ApplicationParty is a relationship object that connects an Application to a MatterParty, defining which participants are included in a specific immigration filing.

It represents the participation of a party in a particular submission event, such as a visa application, extension, administrative review, or appeal.

While MatterParty represents all parties associated with a case engagement, ApplicationParty identifies which of those parties are included in a specific filing.

Examples include:

- Applicant
    
- Dependant
    
- Sponsor
    
- Legal Representative
    

An ApplicationParty record therefore represents “this party participates in this specific application in this role.”

  

Why it exists:  
Immigration matters often involve multiple filings over time, and the set of parties involved in each filing may change.

For example:

- dependants may be added in later applications
    
- sponsors or employers may change
    
- a legal representative may appear on some applications but not others
    

ApplicationParty allows the system to capture the exact participants included in each filing, preserving an accurate record of what was submitted.

This distinction ensures that the system can reconstruct the precise composition of an application at the time of submission.

### 

---

  
  
3) AssertedFact

What it is:  
AssertedFact is a relationship object that records that a Fact has been asserted in a specific context by a particular actor at a particular point in time.

While the Fact entity represents a normalized statement about the world (e.g., “Passport Number = X”), the AssertedFact relationship captures the claim that the fact is believed to be true, including who asserted it, how it was obtained, and the level of confidence.

An AssertedFact therefore represents the assertion event, not the fact itself.

  

Why it exists:  
Facts in the system represent structured knowledge, but that knowledge must be traceable to a source and a context. The AssertedFact relationship separates the fact itself from the assertion that the fact is valid in a given case or application.

This separation allows the system to record:

- who introduced the information
    
- how it was obtained
    
- where it is being used
    
- how confident the system or user is in its accuracy  
      
    

In an agentic system, this is particularly important because information may originate from multiple sources such as clients, caseworkers, automated document extraction, or external systems.

AssertedFact therefore provides the epistemic layer of the system, allowing facts to be tracked, reviewed, and verified without modifying the underlying fact record.

### 

---

  

### 4) FactProvenance

What it is:  
FactProvenance is a relationship object that connects a Fact or AssertedFact to the source information that supports or justifies it. This source is typically a piece of Evidence or Communication, but may also include other traceable sources such as system integrations, call transcripts, notes, or derived computations.

FactProvenance captures the lineage of a fact, allowing the system to show exactly where the information originated and how it was obtained.

Examples of provenance sources include:

- Passport document
    
- Employment contract
    
- Bank statement
    
- Email confirmation
    
- Client interview transcript
    
- Travel Trips
    
- API response from a government registry
    
- System-derived calculation  
      
    

FactProvenance therefore represents the traceable link between structured knowledge and its supporting source material.

  

Why it exists:  
Immigration casework requires clear justification for information used in applications and legal representations. FactProvenance ensures that every fact in the system can be traced back to the underlying source that supports it.

By recording this lineage, the system can:

- demonstrate how information was obtained
    
- explain the basis for assertions made in an application
    
- support regulatory audit and compliance requirements
    
- build trust in automated extraction and reasoning processes  
      
    

FactProvenance therefore provides the explainability layer of the system, ensuring that facts are not simply stored but can be justified through their sources.

### 

---

### 5) EvidenceLink

What it is:  
EvidenceLink is a relationship object that connects a piece of Evidence to a Person or Organisation that the document relates to.

It represents the association between a document and the parties it concerns, allowing a single piece of evidence to be linked to multiple individuals or organisations without duplicating the underlying document.

Examples include:

- A joint bank statement linked to two account holders
    
- A marriage certificate linked to both spouses
    
- An employment contract linked to an applicant and their employer
    
- A passport scan linked to the passport holder  
      
    

EvidenceLink therefore represents who a document relates to, rather than the document itself.

Why it exists:  
Evidence objects represent the underlying artefacts (documents, files, or data). However, many documents relate to more than one person or organisation.

Without EvidenceLink, the system would either:

- duplicate documents for each participant, or
    
- lose the ability to represent shared documents such as joint financial evidence or relationship certificates.  
      
    

EvidenceLink allows a single evidence record to be associated with multiple parties, ensuring both efficient document storage and accurate representation of real-world relationships.

It therefore enables the system to:

- associate documents with the people or organisations they concern
    
- represent shared documents across multiple parties
    
- maintain a clear audit trail of document ownership and relevance  
      
    

EvidenceLink provides the document-to-party association layer within the system.

---

  

### 6) ChecklistItem

What it is:  
ChecklistItem is a relationship object that represents the operational instance of a requirement within a specific Matter or Application. It binds a Requirement Definition (via a Requirement Template) to a case context and tracks the status of work required to satisfy that requirement.

While Requirement Definitions and Requirement Templates describe what must be satisfied, ChecklistItems represent the actionable work required to satisfy those requirements for a specific case.

Examples include:

- Upload passport copy
    
- Provide English language certificate
    
- Verify salary threshold
    
- Submit Certificate of Sponsorship  
      
    

Each ChecklistItem therefore represents “this requirement must be satisfied for this specific case or application.”

Why it exists:  
Requirement Definitions represent abstract legal or procedural rules, but they must be translated into operational tasks during case preparation.

ChecklistItems serve as the execution layer of the requirement system, allowing the platform to track the status of each requirement within a matter or application.

By instantiating checklist items from Requirement Templates, the system can:

- track which requirements are complete or outstanding
    
- assign responsibility for fulfilling requirements
    
- monitor deadlines and escalation conditions
    
- record the evidence or facts that satisfy each requirement  
      
    

ChecklistItem therefore transforms abstract legal requirements into manageable operational work within the case lifecycle.

---

  

### 7) CommunicationParty

What it is:  
CommunicationParty is a relationship object that links a Communication (or CommunicationThread) to a Person or Organisation that participated in the interaction.

It records who was involved in the communication and in what capacity (e.g., sender, recipient, cc, attendee). This allows the system to represent multi-party communications (common in immigration matters involving clients, dependants, sponsors, and employer contacts).

CommunicationParty therefore represents “this party participated in this communication with this role.”

Why it exists:  
A Communication record on its own does not reliably capture structured participation semantics—especially when:

- multiple recipients exist (To/CC/BCC)
    
- a sender is acting on behalf of an organisation
    
- conversations involve both individuals and organisations
    
- the same party appears in many communications across matters  
      
    

CommunicationParty provides a normalized model for participation that supports:

- reliable routing and case association (based on parties involved)
    
- auditability (who received what, when)
    
- agent extraction and follow-up workflows (who needs to respond)
    
- accurate representation of corporate vs individual participants  
      
    

This relationship prevents participation data being trapped as unstructured metadata inside the Communication object.

---

  
  

### 8) FactDiscrepancy

What it is:  
A FactDiscrepancy is a system-generated object that records a material conflict between two or more active assertions or supported values for the same underlying fact.

It exists when the system detects that different sources, assertions, or evidence-backed interpretations produce incompatible values for what should be the same fact.

Examples include:

- Passport scan says John Smith, while CRM intake says Jon Smith
    
- Client states salary is £45,000, while employment contract states £42,000
    
- One document shows date of birth as 10 March 1990, another as 11 March 1990
    
- Travel history email lists a trip that is missing from a later declaration  
      
    

A FactDiscrepancy therefore represents an unresolved conflict in the system’s understanding of the truth.

  

Why it exists:  
In a high-integrity immigration system, conflicting information must not be silently overwritten or ignored. Even when each individual assertion appears credible, the system needs a structured way to surface and manage disagreement.

FactDiscrepancy exists to:

- prevent incorrect or contradictory information being used in applications
    
- stop agents from treating conflicting values as settled truth
    
- create a focused review queue for human advisors
    
- preserve an audit trail of how data conflicts were resolved  
      
    

This is especially important in immigration work, where even small discrepancies in names, dates, travel history, or identity details can lead to refusals, delays, or credibility issues.

FactDiscrepancy therefore provides the conflict detection and resolution layer of the system.

  
**