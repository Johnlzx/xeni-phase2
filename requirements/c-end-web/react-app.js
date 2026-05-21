import React, { useState } from 'react';
import { BrowserRouter as Router } from 'react-router-dom';

const customStyles = {
  root: {
    backgroundColor: '#0d5bf2',
    color: '#ffffff',
    fontFamily: '-apple-system, BlinkMacSystemFont, "Helvetica Neue", "Segoe UI", Roboto, sans-serif',
    WebkitFontSmoothing: 'antialiased',
    minHeight: '100vh',
    display: 'flex',
    overflow: 'hidden',
  },
  aside: {
    width: '320px',
    borderRight: '1px solid rgba(255, 255, 255, 0.25)',
    display: 'flex',
    flexDirection: 'column',
    height: '100vh',
    background: 'rgba(0, 0, 0, 0.05)',
    flexShrink: 0,
  },
  sidebarHeader: {
    padding: '2.5rem 2rem',
  },
  logo: {
    display: 'flex',
    alignItems: 'center',
    gap: '0.75rem',
    fontSize: '1.25rem',
    fontWeight: 300,
    letterSpacing: '-0.01em',
  },
  navSection: {
    flex: 1,
    padding: '0 1rem',
    overflowY: 'auto',
  },
  navGroup: {
    marginBottom: '2rem',
  },
  navGroupTitle: {
    padding: '0.5rem 1rem',
    fontSize: '0.75rem',
    textTransform: 'uppercase',
    letterSpacing: '0.05em',
    color: 'rgba(255, 255, 255, 0.4)',
    marginBottom: '0.5rem',
  },
  navItem: {
    display: 'flex',
    alignItems: 'center',
    gap: '0.75rem',
    padding: '0.875rem 1rem',
    color: '#ffffff',
    textDecoration: 'none',
    fontSize: '0.9375rem',
    borderRadius: '8px',
    transition: 'background-color 0.2s',
    cursor: 'pointer',
  },
  navItemActive: {
    background: 'rgba(255, 255, 255, 0.15)',
    fontWeight: 500,
  },
  navItemHover: {
    background: 'rgba(255, 255, 255, 0.08)',
  },
  appSubmenu: {
    marginTop: '0.25rem',
    paddingLeft: '0.5rem',
    display: 'flex',
    flexDirection: 'column',
    gap: '2px',
  },
  appCard: {
    padding: '0.75rem 1rem',
    borderRadius: '6px',
    background: 'rgba(255, 255, 255, 0.03)',
    border: '1px solid transparent',
    transition: 'all 0.2s',
    cursor: 'pointer',
  },
  appCardSelected: {
    background: 'rgba(255, 255, 255, 0.1)',
    border: '1px solid rgba(255, 255, 255, 0.25)',
  },
  appCardHover: {
    background: 'rgba(255, 255, 255, 0.08)',
    border: '1px solid rgba(255, 255, 255, 0.1)',
  },
  appName: {
    fontSize: '0.875rem',
    display: 'block',
    marginBottom: '0.25rem',
    whiteSpace: 'nowrap',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
  },
  appMeta: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  appStatusTag: {
    fontSize: '0.65rem',
    padding: '2px 6px',
    borderRadius: '4px',
    textTransform: 'uppercase',
    letterSpacing: '0.02em',
    fontWeight: 600,
    background: 'rgba(255, 255, 255, 0.15)',
    color: '#ffffff',
  },
  appStatusTagActive: {
    background: '#ffffff',
    color: '#0d5bf2',
  },
  appRef: {
    fontSize: '0.7rem',
    color: 'rgba(255, 255, 255, 0.4)',
    fontFamily: 'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace',
  },
  mainContainer: {
    flex: 1,
    overflowY: 'auto',
    display: 'flex',
    flexDirection: 'column',
  },
  topbar: {
    padding: '1.5rem 3rem',
    display: 'flex',
    justifyContent: 'flex-end',
    alignItems: 'center',
    borderBottom: '1px solid rgba(255, 255, 255, 0.25)',
  },
  userProfile: {
    display: 'flex',
    gap: '1.5rem',
    alignItems: 'center',
  },
  avatar: {
    width: '32px',
    height: '32px',
    border: '1px solid rgba(255, 255, 255, 0.25)',
    borderRadius: '50%',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    fontSize: '0.75rem',
  },
  main: {
    maxWidth: '900px',
    width: '100%',
    margin: '0 auto',
    padding: '3rem 2rem 6rem 2rem',
  },
  header: {
    marginBottom: '3rem',
  },
  h1: {
    fontSize: '2.25rem',
    fontWeight: 300,
    letterSpacing: '-0.02em',
    marginBottom: '0.5rem',
  },
  h2: {
    fontSize: '1.125rem',
    fontWeight: 400,
    color: 'rgba(255, 255, 255, 0.65)',
  },
  metaStrip: {
    borderTop: '1px solid rgba(255, 255, 255, 0.25)',
    borderBottom: '1px solid rgba(255, 255, 255, 0.25)',
    padding: '1.5rem 0',
    display: 'grid',
    gridTemplateColumns: 'repeat(4, 1fr)',
    gap: '2rem',
    marginBottom: '3rem',
  },
  metaItem: {
    display: 'flex',
    flexDirection: 'column',
    gap: '0.25rem',
  },
  textXs: {
    fontSize: '0.75rem',
    textTransform: 'uppercase',
    letterSpacing: '0.05em',
    color: 'rgba(255, 255, 255, 0.4)',
  },
  textSm: {
    fontSize: '0.875rem',
    lineHeight: 1.4,
  },
  timeline: {
    display: 'flex',
    flexDirection: 'column',
  },
  timelineHeader: {
    paddingBottom: '1rem',
    borderBottom: '1px solid rgba(255, 255, 255, 0.25)',
    color: 'rgba(255, 255, 255, 0.4)',
    display: 'grid',
    gridTemplateColumns: '64px 64px 1fr 120px',
    gap: '1.5rem',
    fontSize: '0.75rem',
    textTransform: 'uppercase',
    letterSpacing: '0.05em',
  },
  timelineRow: {
    display: 'grid',
    gridTemplateColumns: '64px 64px 1fr 120px',
    gap: '1.5rem',
    padding: '2rem 0',
    borderBottom: '1px solid rgba(255, 255, 255, 0.25)',
    opacity: 0.5,
  },
  timelineRowActive: {
    display: 'grid',
    gridTemplateColumns: '64px 64px 1fr 120px',
    gap: '1.5rem',
    padding: '2.5rem 0',
    borderBottom: '1px solid rgba(255, 255, 255, 0.25)',
    opacity: 1,
  },
  numberDisplay: {
    fontSize: '2.5rem',
    fontWeight: 300,
    lineHeight: 1,
    letterSpacing: '-0.03em',
  },
  svgIcon: {
    fill: 'none',
    stroke: 'currentColor',
    strokeWidth: 1.5,
    strokeLinecap: 'round',
    strokeLinejoin: 'round',
  },
};

const LogoIcon = () => (
  <svg style={{ ...customStyles.svgIcon, width: '24px', height: '24px' }} viewBox="0 0 24 24">
    <circle cx="12" cy="12" r="10" strokeWidth="2" />
    <circle cx="12" cy="12" r="4" strokeWidth="2" />
    <path d="M4.93 4.93l14.14 14.14" strokeWidth="2" />
  </svg>
);

const DashboardIcon = () => (
  <svg style={customStyles.svgIcon} width="20" height="20" viewBox="0 0 24 24">
    <rect x="3" y="3" width="7" height="7" />
    <rect x="14" y="3" width="7" height="7" />
    <rect x="14" y="14" width="7" height="7" />
    <rect x="3" y="14" width="7" height="7" />
  </svg>
);

const FolderIcon = () => (
  <svg style={customStyles.svgIcon} width="20" height="20" viewBox="0 0 24 24">
    <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z" />
  </svg>
);

const ChevronDownIcon = () => (
  <svg style={customStyles.svgIcon} width="14" height="14" viewBox="0 0 24 24">
    <path d="M6 9l6 6 6-6" />
  </svg>
);

const SettingsIcon = () => (
  <svg style={customStyles.svgIcon} width="20" height="20" viewBox="0 0 24 24">
    <circle cx="12" cy="12" r="3" />
    <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1 0 2.83 2 2 0 0 1-2.83 0l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-2 2 2 2 0 0 1-2-2v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83 0 2 2 0 0 1 0-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1-2-2 2 2 0 0 1 2-2h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 0-2.83 2 2 0 0 1 2.83 0l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 2-2 2 2 0 0 1 2 2v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 0 2 2 0 0 1 0 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 2 2 2 2 0 0 1-2 2h-.09a1.65 1.65 0 0 0-1.51 1z" />
  </svg>
);

const CheckIcon = () => (
  <svg style={customStyles.svgIcon} width="24" height="24" viewBox="0 0 24 24">
    <path d="M20 6L9 17l-5-5" />
  </svg>
);

const RefreshIcon = () => (
  <svg style={customStyles.svgIcon} width="24" height="24" viewBox="0 0 24 24">
    <path d="M21.5 2v6h-6M21.34 15.57a10 10 0 1 1-.22-10.27l-3.26 3.26" />
  </svg>
);

const applications = [
  {
    id: 1,
    name: 'UK Standard Visitor',
    ref: 'UK-V-88392-A',
    status: 'Processing',
    statusActive: true,
  },
  {
    id: 2,
    name: 'Schengen (France)',
    ref: 'FR-S-11022-C',
    status: 'Draft',
    statusActive: false,
  },
  {
    id: 3,
    name: 'US B1/B2 Visa',
    ref: 'US-B-99201-X',
    status: 'Completed',
    statusActive: false,
  },
];

const AppCard = ({ app, isSelected, onClick }) => {
  const [hovered, setHovered] = useState(false);

  const cardStyle = {
    ...customStyles.appCard,
    ...(isSelected ? customStyles.appCardSelected : {}),
    ...(hovered && !isSelected ? customStyles.appCardHover : {}),
  };

  return (
    <div
      style={cardStyle}
      onClick={onClick}
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
    >
      <span style={customStyles.appName}>{app.name}</span>
      <div style={customStyles.appMeta}>
        <span style={customStyles.appRef}>{app.ref}</span>
        <span
          style={{
            ...customStyles.appStatusTag,
            ...(app.statusActive ? customStyles.appStatusTagActive : {}),
          }}
        >
          {app.status}
        </span>
      </div>
    </div>
  );
};

const NavItem = ({ children, isActive, onClick, style }) => {
  const [hovered, setHovered] = useState(false);

  const itemStyle = {
    ...customStyles.navItem,
    ...(isActive ? customStyles.navItemActive : {}),
    ...(hovered && !isActive ? customStyles.navItemHover : {}),
    ...style,
  };

  return (
    <div
      style={itemStyle}
      onClick={onClick}
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
    >
      {children}
    </div>
  );
};

const Sidebar = ({ selectedApp, onSelectApp, applicationsOpen, onToggleApplications, activeNav, onNavChange }) => {
  return (
    <aside style={customStyles.aside}>
      <div style={customStyles.sidebarHeader}>
        <div style={customStyles.logo}>
          <LogoIcon />
          Visamet
        </div>
      </div>

      <nav style={customStyles.navSection}>
        <div style={customStyles.navGroup}>
          <NavItem
            isActive={activeNav === 'dashboard'}
            onClick={() => onNavChange('dashboard')}
          >
            <DashboardIcon />
            Dashboard
          </NavItem>

          <NavItem
            isActive={activeNav === 'applications'}
            onClick={() => {
              onNavChange('applications');
              onToggleApplications();
            }}
          >
            <FolderIcon />
            My Applications
            <span style={{ marginLeft: 'auto', display: 'flex', alignItems: 'center' }}>
              <ChevronDownIcon />
            </span>
          </NavItem>

          {applicationsOpen && (
            <div style={customStyles.appSubmenu}>
              {applications.map((app) => (
                <AppCard
                  key={app.id}
                  app={app}
                  isSelected={selectedApp === app.id}
                  onClick={() => onSelectApp(app.id)}
                />
              ))}
            </div>
          )}
        </div>

        <div style={customStyles.navGroup}>
          <div style={customStyles.navGroupTitle}>Settings</div>
          <NavItem
            isActive={activeNav === 'preferences'}
            onClick={() => onNavChange('preferences')}
          >
            <SettingsIcon />
            Preferences
          </NavItem>
        </div>
      </nav>
    </aside>
  );
};

const Topbar = () => (
  <nav style={customStyles.topbar}>
    <div style={customStyles.userProfile}>
      <span style={{ fontSize: '0.875rem', opacity: 0.8 }}>John Doe</span>
      <div style={customStyles.avatar}>JD</div>
    </div>
  </nav>
);

const MetaStrip = () => (
  <div style={customStyles.metaStrip}>
    <div style={customStyles.metaItem}>
      <span style={customStyles.textXs}>Submission Date</span>
      <span style={customStyles.textSm}>Oct 12, 2023</span>
    </div>
    <div style={customStyles.metaItem}>
      <span style={customStyles.textXs}>Location</span>
      <span style={customStyles.textSm}>TLScontact Shenzhen</span>
    </div>
    <div style={customStyles.metaItem}>
      <span style={customStyles.textXs}>Est. Processing</span>
      <span style={customStyles.textSm}>15 Working Days</span>
    </div>
    <div style={customStyles.metaItem}>
      <span style={customStyles.textXs}>Current Stage</span>
      <span style={customStyles.textSm}>Decision Making Centre</span>
    </div>
  </div>
);

const Timeline = () => (
  <div style={customStyles.timeline}>
    <div style={customStyles.timelineHeader}>
      <div>State</div>
      <div>Step</div>
      <div>Details</div>
      <div style={{ textAlign: 'right' }}>Status / Date</div>
    </div>

    <div style={customStyles.timelineRow}>
      <div style={{ paddingTop: '5px' }}>
        <CheckIcon />
      </div>
      <div>
        <span style={customStyles.numberDisplay}>1</span>
      </div>
      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem' }}>
        <h3 style={{ fontWeight: 400, fontSize: '1.125rem' }}>Application Submitted</h3>
        <p style={{ ...customStyles.textSm, color: 'rgba(255, 255, 255, 0.65)' }}>
          Online form completed and visa fee paid successfully.
        </p>
      </div>
      <div style={{ textAlign: 'right', color: 'rgba(255, 255, 255, 0.65)', fontSize: '0.875rem' }}>
        Oct 12
      </div>
    </div>

    <div style={customStyles.timelineRowActive}>
      <div style={{ paddingTop: '5px' }}>
        <RefreshIcon />
      </div>
      <div>
        <span style={customStyles.numberDisplay}>3</span>
      </div>
      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem' }}>
        <h3 style={{ fontWeight: 400, fontSize: '1.125rem' }}>Transferred to DMC</h3>
        <p style={{ ...customStyles.textSm, color: 'rgba(255, 255, 255, 0.65)' }}>
          Your application is currently awaiting review by an Entry Clearance Officer.
        </p>
      </div>
      <div style={{ textAlign: 'right' }}>
        <span style={{ fontSize: '0.875rem', display: 'block' }}>In Progress</span>
        <span style={customStyles.textXs}>Since Oct 18</span>
      </div>
    </div>
  </div>
);

const ApplicationView = () => (
  <main style={customStyles.main}>
    <header style={customStyles.header}>
      <h1 style={customStyles.h1}>United Kingdom Standard Visitor</h1>
      <h2 style={customStyles.h2}>Application Status Tracker for John Doe</h2>
    </header>
    <MetaStrip />
    <Timeline />
  </main>
);

const DashboardView = () => (
  <main style={customStyles.main}>
    <header style={customStyles.header}>
      <h1 style={customStyles.h1}>Dashboard</h1>
      <h2 style={customStyles.h2}>Welcome back, John Doe</h2>
    </header>
    <div style={{ ...customStyles.metaStrip, gridTemplateColumns: 'repeat(3, 1fr)' }}>
      <div style={customStyles.metaItem}>
        <span style={customStyles.textXs}>Total Applications</span>
        <span style={{ ...customStyles.textSm, fontSize: '2rem', fontWeight: 300, letterSpacing: '-0.02em' }}>3</span>
      </div>
      <div style={customStyles.metaItem}>
        <span style={customStyles.textXs}>In Progress</span>
        <span style={{ ...customStyles.textSm, fontSize: '2rem', fontWeight: 300, letterSpacing: '-0.02em' }}>1</span>
      </div>
      <div style={customStyles.metaItem}>
        <span style={customStyles.textXs}>Completed</span>
        <span style={{ ...customStyles.textSm, fontSize: '2rem', fontWeight: 300, letterSpacing: '-0.02em' }}>1</span>
      </div>
    </div>
    <p style={{ color: 'rgba(255,255,255,0.65)', fontSize: '0.9375rem', lineHeight: 1.6 }}>
      Select an application from the sidebar to view its status and details.
    </p>
  </main>
);

const PreferencesView = () => (
  <main style={customStyles.main}>
    <header style={customStyles.header}>
      <h1 style={customStyles.h1}>Preferences</h1>
      <h2 style={customStyles.h2}>Manage your account settings</h2>
    </header>
    <div style={{ ...customStyles.metaStrip, gridTemplateColumns: '1fr' }}>
      <div style={customStyles.metaItem}>
        <span style={customStyles.textXs}>Account</span>
        <span style={customStyles.textSm}>John Doe</span>
      </div>
    </div>
    <p style={{ color: 'rgba(255,255,255,0.65)', fontSize: '0.9375rem', lineHeight: 1.6 }}>
      Preferences settings are coming soon.
    </p>
  </main>
);

const App = () => {
  const [selectedApp, setSelectedApp] = useState(1);
  const [applicationsOpen, setApplicationsOpen] = useState(true);
  const [activeNav, setActiveNav] = useState('applications');

  const handleToggleApplications = () => {
    setApplicationsOpen((prev) => !prev);
  };

  const handleSelectApp = (id) => {
    setSelectedApp(id);
    setActiveNav('applications');
  };

  const handleNavChange = (nav) => {
    setActiveNav(nav);
    if (nav !== 'applications') {
      setSelectedApp(null);
    }
  };

  const renderContent = () => {
    if (activeNav === 'dashboard') return <DashboardView />;
    if (activeNav === 'preferences') return <PreferencesView />;
    if (activeNav === 'applications' && selectedApp) return <ApplicationView />;
    return <DashboardView />;
  };

  return (
    <Router basename="/">
      <div style={customStyles.root}>
        <Sidebar
          selectedApp={selectedApp}
          onSelectApp={handleSelectApp}
          applicationsOpen={applicationsOpen}
          onToggleApplications={handleToggleApplications}
          activeNav={activeNav}
          onNavChange={handleNavChange}
        />
        <div style={customStyles.mainContainer}>
          <Topbar />
          {renderContent()}
        </div>
      </div>
    </Router>
  );
};

export default App;