// The reader's own PDF books, kept in the browser's file store (IndexedDB) on this phone.
// They never leave the phone and are not part of the app or of a backup.
const DB = 'deeproot-files';
const STORE = 'pdfs';

function open(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB, 1);
    req.onupgradeneeded = () => req.result.createObjectStore(STORE);
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

async function run<T>(mode: IDBTransactionMode, work: (s: IDBObjectStore) => IDBRequest): Promise<T> {
  const db = await open();
  return new Promise<T>((resolve, reject) => {
    const tx = db.transaction(STORE, mode);
    const req = work(tx.objectStore(STORE));
    tx.oncomplete = () => { db.close(); resolve(req.result as T); };
    tx.onerror = () => { db.close(); reject(tx.error); };
    tx.onabort = () => { db.close(); reject(tx.error ?? new Error('Storage was refused')); };
  });
}

// Kept as plain bytes: some browsers cannot keep a file object in this store.
export const savePdf = async (id: string, file: Blob) => {
  const bytes = await file.arrayBuffer();
  return run<void>('readwrite', s => s.put(bytes, id));
};
export const readPdf = (id: string) => run<ArrayBuffer | undefined>('readonly', s => s.get(id));
export const deletePdf = (id: string) => run<void>('readwrite', s => s.delete(id));
