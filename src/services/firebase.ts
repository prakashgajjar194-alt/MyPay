import { initializeApp, getApps, getApp } from 'firebase/app';
import { getAuth } from 'firebase/auth';
import { getFirestore } from 'firebase/firestore';
import firebaseConfigData from '../../firebase-applet-config.json';

const firebaseConfig = {
  projectId: firebaseConfigData.projectId || 'gen-lang-client-0695068481',
  appId: firebaseConfigData.appId || '1:601623036336:web:d38e34358217b8eaba5675',
  apiKey: firebaseConfigData.apiKey || 'AIzaSyCYsO2xP_uJkr1u9HHhz8h6hpotRL-JkqI',
  authDomain: firebaseConfigData.authDomain || 'gen-lang-client-0695068481.firebaseapp.com',
  storageBucket: firebaseConfigData.storageBucket || 'gen-lang-client-0695068481.firebasestorage.app',
  messagingSenderId: firebaseConfigData.messagingSenderId || '601623036336',
};

// Initialize Firebase App singleton
export const app = getApps().length > 0 ? getApp() : initializeApp(firebaseConfig);

// Initialize Firebase Auth
export const auth = getAuth(app);

// Initialize Cloud Firestore using the designated firestoreDatabaseId
const databaseId = firebaseConfigData.firestoreDatabaseId || 'ai-studio-vyapartrustupipo-738b0c7e-51ba-40d9-8dba-873a6a0258a2';
export const db = getFirestore(app, databaseId);

export default app;
